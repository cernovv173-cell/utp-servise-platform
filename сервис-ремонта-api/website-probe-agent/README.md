# Regional website probe agent

A small, stateless HTTP service for one self-managed VPS location. It accepts a site **origin only**, checks the public root with `HEAD` (and a one-byte ranged `GET` only when `HEAD` is unsupported), does not follow redirects, and returns only availability, HTTP status, elapsed time and TLS metadata. It never stores domains or results and never reads or returns page content.

## Security and network requirements

- Put the service behind a trusted HTTPS reverse proxy and configure the API to use that public HTTPS endpoint. The API reaches VPS probes through the Amazi outbound proxy; therefore each probe needs a reachable HTTPS hostname. Do not expose this service over plain public HTTP.
- Use a different random bearer secret for every region. The service requires at least 32 characters. Keep it only in the VPS secret manager and the API's private environment; never commit or print it.
- Restrict inbound traffic at the VPS firewall where practical. Authentication, request-size limits, concurrency limits and a per-token cooldown are enforced by the agent as well.
- DNS is resolved on the VPS, all returned addresses must be public, and the request pins one validated address to prevent a DNS-rebinding change between validation and connection. Private, loopback, link-local, shared, multicast, documentation and other reserved address ranges are blocked. Redirects are not followed.
- Requests have an 8-second socket timeout. The agent captures response headers only; it destroys the response stream immediately and never saves or returns the site's body.
- The site origin is visible to the API, Amazi's outbound-proxy service and the selected VPS/hosting provider. Network operators may see connection metadata and may process or retain operational logs under their own policies. The application does not persist check history; this design avoids a public monitoring network but does not make the domain invisible to infrastructure providers.

## Run in a container

Set `WEBSITE_PROBE_TOKEN` through the server's secret manager (at least 32 random characters), then run the image behind HTTPS termination:

```sh
docker build -t samurai-website-probe .
docker run --rm --read-only --cap-drop=ALL --security-opt=no-new-privileges \
  -p 127.0.0.1:8080:8080 -e WEBSITE_PROBE_TOKEN="$WEBSITE_PROBE_TOKEN" \
  samurai-website-probe
```

The host reverse proxy should forward only `POST /v1/check` and optionally `GET /health` to `127.0.0.1:8080`. Use separate hostnames and secrets for RU, KZ, DE and US. The API environment uses `WEBSITE_PROBE_RU_URL` / `WEBSITE_PROBE_RU_TOKEN`, and likewise `KZ`, `DE` and `US`; each URL must be an HTTPS `/v1/check` endpoint. Until a region pair is configured, the app reports it as **not configured** rather than pretending a check ran.

## Response contract

`POST /v1/check` accepts `{"origin":"https://example.org"}` and returns one small JSON object:

```json
{
  "reachable": true,
  "httpStatus": 200,
  "latencyMs": 84,
  "tlsValid": true,
  "tlsExpiresAt": "2027-04-12T23:59:59.000Z",
  "errorCode": null
}
```

TLS fields are `null` for plain HTTP. A failed TLS handshake reports `tls_error`; DNS failures report `dns_error`; other network failures report `network_error`. No hostname, IP address, redirect target, response header or page content is returned.
