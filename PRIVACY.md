# Unbar privacy note

Unbar is a DNS-tunnel VPN client. There is no account, no sign-up, no user
ID, and no built-in server: you only connect to a server you added yourself.
The app contains no analytics, advertising, or crash-reporting SDKs and
sends no data to the app's author.

## What the server sees

Like any VPN, the server you connect to sees the destinations of your
traffic. Only connect to a server whose operator you trust. Unbar ships
with no server of its own, so that trust decision is yours.

## What the network sees

The tunnel carries your traffic as DNS queries to your server's zone, and
data comes back inside DNS answers. Anyone watching the network sees the
zone name and the volume and timing of your queries, even though they
cannot see inside the tunnel.

## Iran geo bypass

Iran geo bypass is **off by default**, so `.ir` domains and Iranian IPs go
through the tunnel. If you turn it on, those sites connect directly instead:
the network sees the destination, timing and (for non-HTTPS traffic) content
of those connections, and your real IP is visible to those sites.

## The app's own traffic is outside the tunnel

The update check, subscription refreshes, and resolver scans are done by
the app itself and do not go through the tunnel. On Android the app itself
is excluded from the VPN, so the tunnel's outbound DNS queries do not loop
back through it. That means when the app opens, the subscription host and
GitHub can see your real IP.

## Subscription links are bearer credentials

A subscription link is a bearer credential for your server: anyone who has
the link can fetch your servers and use the server. Never publish or share
it. If it leaks, rotate the server key.

## Diagnostic logs

Diagnostic logs are **off by default** and stored only on your phone. They
are never uploaded anywhere.

## Permissions

The app asks only for what the tunnel needs: internet and network state,
camera (only to scan a config QR code), a foreground service (to keep the
tunnel alive), notifications (to show connection status), an optional
battery-optimization exemption (for connection stability), and viewing
installed apps (only for per-app routing on Android).
