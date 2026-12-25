# Nissan sign-in

Sign-in uses OneID (OAuth 2.0 authorisation code with PKCE), then exchanges the OneID ID token for a Kamereon token used
on all data calls.

Everything here is [verified](./README.md#verified-and-unverified) unless marked otherwise.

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

There is no client secret.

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

`CODE_CHALLENGE` is the SHA-256 hash of a 32-byte random verifier, both encoded as unpadded URL-safe Base64.

Useful optional parameters when not using a web view:

| Parameter | Effect |
|---|---|
| `response_mode=form_post` | Returns the code in an HTML page instead of redirecting to `com://…` |
| `prompt=login` | Forces the login form even if cookies hold a session (avoids reusing a previous account) |

### 2. Post credentials

The response contains an HTML form with ID `loginForm`. Post it to `commonauth`:

```
POST https://login.mynissan-account.com/commonauth
Content-Type: application/x-www-form-urlencoded
Origin: https://login.mynissan-account.com
Referer: SIGN_IN_PAGE_URL

sessionDataKey=...&regionCode=...&userName=EMAIL&username=REGION_CODE/EMAIL&password=PASSWORD
```

- Reuse cookies from step 1 and copy all hidden inputs (`sessionDataKey`, `regionCode`, etc.).
- Send `EMAIL` in `userName` and `REGION_CODE/EMAIL` in `username`.
- Use an HTML parser — the markup mixes single/double quotes and occasionally omits spaces between attributes.

### 3. Read the authorisation code

| Outcome | Response |
|---|---|
| Success (`form_post`) | `200` with `<input type="hidden" name="code"value="CODE"/>` |
| Success (redirect) | `302` with `Location: com://wso2.service.nci?code=CODE&…` |
| Wrong credentials | `200` returning the login form again |
| Other failure (unverified) | `error` parameter instead of `code` |

Disable automatic redirects: OkHttp won't follow unknown schemes, and `URLSession` fails with `NSURLErrorDomain -1002`.

### 4. Exchange the code for OneID tokens

```
POST https://login.mynissan-account.com/oauth2/token
Content-Type: application/x-www-form-urlencoded

grant_type=authorization_code&client_id=CLIENT_ID&redirect_uri=com://wso2.service.nci&code=CODE&code_verifier=CODE_VERIFIER
```

```json
{ "access_token": "…", "refresh_token": "…", "id_token": "…", "token_type": "…", "expires_in": 3600 }
```

Keep `id_token`.

### 5. Get the Kamereon token

```
POST https://nci-bff-web-prod.apps.eu2.kamereon.io/bff-web/v1/oauth2/access_token?platform=Android
Authorization: ID_TOKEN
Content-Type: application/vnd.api+json
```

Send `ID_TOKEN` without a `Bearer` prefix and with no body. The response has the same shape as step 4; keep
`access_token` and `refresh_token`.

## Refresh the Kamereon token

```
POST https://nci-bff-web-prod.apps.eu2.kamereon.io/bff-web/v1/oauth2/refresh-token?platform=Android
Authorization: KAMEREON_REFRESH_TOKEN
Content-Type: application/vnd.api+json

{"scope":"openid profile vehicles"}
```

No `Bearer` prefix. If the response omits `refresh_token`, keep the old one (unverified).

To revoke: `POST bff-web/v1/oauth2/revoke/refresh-token?platform=Android` with the same `Authorization` header
(unverified).

## Headers on data calls

```
Authorization: Bearer KAMEREON_ACCESS_TOKEN
Content-Type: application/vnd.api+json
Accept: */*
isNewKMREnvironment: TRUE
```

- Only send `isNewKMREnvironment` to `bff-web`.
- Always send `Accept: */*`. `bff-web` returns `406` for `application/json` on `charges` and for `application/vnd.api+json`
  on `battery-status`.
- No API key is needed for Nissan calls.

On `401`, refresh the token once and retry. Do not refresh on `403` — that means the car doesn't support the endpoint.

## User ID

```
GET https://alliance-platform-usersadapter-prod.apps.eu2.kamereon.io/user-adapter/v1/users/current
```

`userId` sits at the root of the JSON response (not under `data`) and is required for the
[vehicle list](./nissan-endpoints.md#vehicle-list).
