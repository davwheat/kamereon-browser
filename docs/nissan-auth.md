# Nissan sign-in

The NissanConnect Services app signs in with OAuth 2.0 (authorisation code with PKCE) against OneID, and then exchanges the OneID
ID token for a Kamereon token. All data calls use the Kamereon token.

Marks such as **Live** and **APK** are explained in the [overview](./README.md#how-reliable-each-statement-is).

## Hosts

| Name | URL | Source |
|---|---|---|
| OneID | `https://login.mynissan-account.com` | APK, Live |
| bff-web | `https://nci-bff-web-prod.apps.eu2.kamereon.io/bff-web` | APK, Live |
| car-adapter | `https://alliance-platform-caradapter-prod.apps.eu2.kamereon.io/car-adapter` | APK, Live |
| user-adapter | `https://alliance-platform-usersadapter-prod.apps.eu2.kamereon.io/user-adapter` | APK, Live |
| polling | `https://alliance-platform-action-status-polling-prod.apps.eu2.kamereon.io` | APK |
| notifications | `https://alliance-platform-notifications-prod.apps.eu2.kamereon.io/notifications` | APK |

## Client values

| Value | Content | Source |
|---|---|---|
| `client_id` | `ZM3WK7ax1OtQKYQ8Qqzcv5VgiA8a` | Client (evcc), Live |
| `redirect_uri` | `com://wso2.service.nci` | Client, Live. The APK manifest declares this scheme. |
| `scope` | `openid name profile email offline_access` | APK, Live |

The `client_id` and the redirect URI aren't in the APK's Java code: the app reads them from a native library
(`libSecureAPIKey.so`) that the base APK doesn't contain. No client secret is used anywhere.

## Flow

### 1. Open the authorisation page

```
GET https://login.mynissan-account.com/oauth2/authorize
  ?response_type=code
  &client_id=CLIENT_ID
  &redirect_uri=com://wso2.service.nci
  &state=request_0
  &scope=openid+name+profile+email+offline_access
  &code_challenge=CODE_CHALLENGE
  &code_challenge_method=S256
  &locale=en_GB
  &brand=Nissan
  &client=mynissanapp
```

- `CODE_VERIFIER`: 32 random bytes, Base64 URL-safe, no padding. (APK)
- `CODE_CHALLENGE`: SHA-256 of the verifier, same encoding. (APK)
- `locale`: device language, underscore, country. (APK)

Two optional parameters that the app doesn't send, and that a scripted client wants (Live):

| Parameter | Effect |
|---|---|
| `response_mode=form_post` | OneID returns the code in an HTML page instead of a redirect to `com://…`. Use it when the HTTP stack can't stop at a custom-scheme redirect. |
| `prompt=login` | Forces the sign-in form even when the cookie jar still holds a session. Without it, signing in to a second account can silently reuse the first one. |

The app itself shows this page in a web view and intercepts the navigation to the redirect URI when the URL contains `code=`. (APK)

### 2. Post the credentials (scripted clients only)

The response to step 1 is an HTML sign-in page that contains a form with the ID `loginForm`. Post it to `commonauth`,
resolved against the page URL (`https://login.mynissan-account.com/commonauth`). (Live)

```
POST https://login.mynissan-account.com/commonauth
Content-Type: application/x-www-form-urlencoded
Origin: https://login.mynissan-account.com
Referer: URL_OF_THE_SIGN_IN_PAGE

sessionDataKey=...&regionCode=...&userName=EMAIL&username=REGION_CODE/EMAIL&password=PASSWORD
```

- Keep the cookies from step 1.
- Copy every hidden input of the form. `sessionDataKey` and `regionCode` are the ones seen. (Live)
- `userName` is the email address. `username` is `REGION_CODE/EMAIL`, which the page's script builds before it submits. (Live)
- In the live page, the value of `sessionDataKey` is in single quotes. Parse attributes with either quote style. (Live)

### 3. Read the authorisation code

| Outcome | What it looks like | Source |
|---|---|---|
| Success with `form_post` | `200` with a page that contains `<input type="hidden" name="code"value="CODE"/>`. There's no space between the two attributes. | Live |
| Success without `form_post` | `302` with `Location: com://wso2.service.nci?code=CODE&…` | Live |
| Wrong credentials | The sign-in form comes back. | Live |
| Other failure | An `error` parameter in place of `code`. | APK |

### 4. Exchange the code for OneID tokens

```
POST https://login.mynissan-account.com/oauth2/token
Content-Type: application/x-www-form-urlencoded

grant_type=authorization_code&client_id=CLIENT_ID&redirect_uri=com://wso2.service.nci&code=CODE&code_verifier=CODE_VERIFIER
```

Response (APK, Live):

```json
{ "access_token": "…", "refresh_token": "…", "id_token": "…", "token_type": "…", "expires_in": 3600 }
```

Keep the `id_token`. An empty request answers `invalid_grant`. (Live)

The OneID token can be refreshed with `grant_type=refresh_token&client_id=CLIENT_ID&refresh_token=…`, and revoked with
`POST /oauth2/revoke` (`client_id`, `token`). (APK)

### 5. Get the Kamereon token

```
POST https://nci-bff-web-prod.apps.eu2.kamereon.io/bff-web/v1/oauth2/access_token?platform=Android
Authorization: ID_TOKEN
Content-Type: application/vnd.api+json
```

- The `Authorization` value is the raw OneID `id_token`, with no `Bearer` prefix. (APK, Live)
- No body. (APK)
- The response has the same shape as step 4. Keep `access_token` and `refresh_token`. (Live)

### 6. Refresh the Kamereon token

```
POST https://nci-bff-web-prod.apps.eu2.kamereon.io/bff-web/v1/oauth2/refresh-token?platform=Android
Authorization: KAMEREON_REFRESH_TOKEN
Content-Type: application/vnd.api+json

{"scope":"openid profile vehicles"}
```

- The `Authorization` value is the raw refresh token, with no prefix. (APK, Live)
- If the response has no `refresh_token`, keep the previous one. (APK)
- The app refreshes at 90% of `expires_in`, and also after any `401`, replaying the request with `X-Token-Retry: true`. (APK)
- Revocation: `POST bff-web/v1/oauth2/revoke/refresh-token?platform=Android`, same `Authorization` value. (APK)

## Headers on data calls

```
Authorization: Bearer KAMEREON_ACCESS_TOKEN
Content-Type: application/vnd.api+json
Accept: */*
isNewKMREnvironment: TRUE        (bff-web only)
```

- The token type is `Bearer`. (Live)
- **Send `Accept: */*`.** bff-web answers `406` to `Accept: application/json` on `charges`, and `406` to
  `Accept: application/vnd.api+json` on `battery-status`. (Live)
- The app also sends `App-Version: 4.4.0(2246)` and a `User-Agent` of the form
  `MyNISSAN/4.4.0 (eu.nissan.nissanconnect.services; build:2246; Android SDK 34) okhttp/…`. Neither was needed. (APK, Live)
- No `apikey` header exists on the Nissan side. (APK)
- The app pins certificates. That matters only for traffic interception, not for a third-party client. (APK)

## User ID

```
GET https://alliance-platform-usersadapter-prod.apps.eu2.kamereon.io/user-adapter/v1/users/current
```

The response has `userId` at the root of the JSON object, not under `data`. (Live) The vehicle list needs it.

The app also decodes the `customerid` claim of the OneID `id_token` as an application user ID. Whether it equals `userId` isn't known. (APK)

## Other sign-in calls in the app

Not needed by a third-party client. (APK)

- `POST bff-web/v1/users` with `Authorization: Bearer ID_TOKEN` and the body
  `{"data":{"type":"User","attributes":{"realm":"…","idp":"…"}}}` creates the Kamereon user at first sign-in. The realm and IdP values are native.
- `GET bff-web/v4/users` with the headers `Client-Token: ONEID_ACCESS_TOKEN`, `language`, `countryCode`, and `brand` returns the profile
  (`id`, `firstName`, `lastName`, `email`, `mobileNumber`, `address`, `vehicles.owned[]`, and more).

## Probing without a token

Without a token, every known bff-web path answers `401` and an unknown path answers `404`, so the routes can be confirmed without an
account. car-adapter and user-adapter answer `401` to any path, so that check says nothing about them. (Live)
