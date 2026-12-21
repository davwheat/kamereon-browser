# Nissan sign-in

The app signs in to OneID with OAuth 2.0 (authorisation code with PKCE), and then exchanges the OneID ID token for a Kamereon
token. All data calls use the Kamereon token.

Statements in this page are [verified](./README.md#verified-and-unverified-statements) unless marked otherwise.

## Hosts

| Name | URL |
|---|---|
| OneID | `https://login.mynissan-account.com` |
| bff-web | `https://nci-bff-web-prod.apps.eu2.kamereon.io/bff-web` |
| car-adapter | `https://alliance-platform-caradapter-prod.apps.eu2.kamereon.io/car-adapter` |
| user-adapter | `https://alliance-platform-usersadapter-prod.apps.eu2.kamereon.io/user-adapter` |
| polling (unverified) | `https://alliance-platform-action-status-polling-prod.apps.eu2.kamereon.io` |

## Client values

| Value | Content |
|---|---|
| `client_id` | `ZM3WK7ax1OtQKYQ8Qqzcv5VgiA8a`, as published by [evcc](https://github.com/evcc-io/evcc) |
| `redirect_uri` | `com://wso2.service.nci` |
| `scope` | `openid name profile email offline_access` |

There's no client secret.

## Sign in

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

Replace `CODE_CHALLENGE` with the SHA-256 hash of the code verifier. The verifier is 32 random bytes. Encode both as URL-safe
Base64 without padding.

Two optional parameters help a client that doesn't use a web view:

| Parameter | Effect |
|---|---|
| `response_mode=form_post` | OneID returns the code in an HTML page instead of a redirect to `com://…`. |
| `prompt=login` | OneID shows the sign-in form even when the cookie jar holds a session. Without it, a second account's sign-in can reuse the first account's session. |

### 2. Post the credentials

The response is an HTML page with a form whose ID is `loginForm`. Post the form to `commonauth`:

```
POST https://login.mynissan-account.com/commonauth
Content-Type: application/x-www-form-urlencoded
Origin: https://login.mynissan-account.com
Referer: SIGN_IN_PAGE_URL

sessionDataKey=...&regionCode=...&userName=EMAIL&username=REGION_CODE/EMAIL&password=PASSWORD
```

- Send the cookies from step 1.
- Copy every hidden input of the form, including `sessionDataKey` and `regionCode`.
- Send the email address in `userName`, and `REGION_CODE/EMAIL` in `username`. The page's script builds the second value.
- Use an HTML parser. The page mixes single and double quotes, and it can omit the space between attributes.

### 3. Read the authorisation code

| Outcome | Response |
|---|---|
| Success with `form_post` | `200` with a page that contains `<input type="hidden" name="code"value="CODE"/>` |
| Success without `form_post` | `302` with `Location: com://wso2.service.nci?code=CODE&…` |
| Wrong credentials | `200` with the sign-in form again |
| Other failure (unverified) | An `error` parameter instead of `code` |

Turn off automatic redirects for this call. OkHttp doesn't follow a redirect to an unknown scheme, and `URLSession` fails with
`NSURLErrorDomain -1002`.

### 4. Exchange the code for OneID tokens

```
POST https://login.mynissan-account.com/oauth2/token
Content-Type: application/x-www-form-urlencoded

grant_type=authorization_code&client_id=CLIENT_ID&redirect_uri=com://wso2.service.nci&code=CODE&code_verifier=CODE_VERIFIER
```

```json
{ "access_token": "…", "refresh_token": "…", "id_token": "…", "token_type": "…", "expires_in": 3600 }
```

Keep the `id_token`.

### 5. Get the Kamereon token

```
POST https://nci-bff-web-prod.apps.eu2.kamereon.io/bff-web/v1/oauth2/access_token?platform=Android
Authorization: ID_TOKEN
Content-Type: application/vnd.api+json
```

Send the ID token without a `Bearer` prefix, and send no body. The response has the same shape as in step 4. Keep the
`access_token` and the `refresh_token`.

## Refresh the Kamereon token

```
POST https://nci-bff-web-prod.apps.eu2.kamereon.io/bff-web/v1/oauth2/refresh-token?platform=Android
Authorization: KAMEREON_REFRESH_TOKEN
Content-Type: application/vnd.api+json

{"scope":"openid profile vehicles"}
```

Send the refresh token without a `Bearer` prefix. If the response has no `refresh_token`, keep the previous one (unverified).

To revoke the token, send `POST bff-web/v1/oauth2/revoke/refresh-token?platform=Android` with the same `Authorization` value
(unverified).

## Headers on data calls

```
Authorization: Bearer KAMEREON_ACCESS_TOKEN
Content-Type: application/vnd.api+json
Accept: */*
isNewKMREnvironment: TRUE
```

- Send `isNewKMREnvironment` only to bff-web.
- Send `Accept: */*`. bff-web answers `406` to `application/json` on `charges`, and to `application/vnd.api+json` on
  `battery-status`.
- Nissan calls need no API key.

On a `401`, refresh the token once and repeat the call. Don't refresh on a `403`, which means that the car doesn't support the
request.

## User ID

```
GET https://alliance-platform-usersadapter-prod.apps.eu2.kamereon.io/user-adapter/v1/users/current
```

The response has `userId` at the root of the JSON object, not under `data`. The [vehicle list](./nissan-endpoints.md#vehicle-list)
needs it.
