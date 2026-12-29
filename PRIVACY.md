# Unbar privacy note

This note describes Unbar **1.1.0**.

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

## Config links ask first

Opening an `unbar://` link shows a confirmation with the server's name,
zone, and key fingerprint before anything is added, and the imported
server is never activated automatically. A link cannot silently switch
you to someone else's server.

## iOS DNS is DoH-only

On iOS, all DNS goes over HTTPS to the server's resolvers. No plain DNS
is sent, so the operator cannot read the domains you visit from DNS
traffic.

## Psiphon (optional, off by default)

Psiphon is **off unless you turn it on**. When it is on, your traffic
exits through Psiphon's network from the country you chose (or the
fastest, on Auto), so Psiphon's servers see the destinations of that
traffic, like any VPN. Psiphon itself connects only inside the Unbar
tunnel: your network operator still sees only DNS queries to your
server's zone, and your Unbar server sees a connection to a Psiphon
server, not your destinations. Until Psiphon connects, traffic is
held rather than sent without it. Iranian sites still connect
directly when Iran geo bypass is on. Psiphon keeps its server list
and connection data in the app's private storage on your phone.

## Iran geo bypass

Iran geo bypass is **on for a fresh install**; an existing install's previous choice is not changed.
When it is on, `.ir` domains, other listed Iranian sites and Iranian IPs connect directly instead of
going through the tunnel:
the network sees the destination, timing and (for non-HTTPS traffic) content
of those connections, and your real IP is visible to those sites.

## The app's own traffic

While the tunnel is connected, the update check, subscription refreshes and
geo list downloads (the Iranian site and IP lists for Iran geo bypass,
fetched from GitHub through the tunnel while connected with geo bypass on,
refreshed automatically when a day old, or manually with "Update geo files") go **through the tunnel**: the network sees only DNS
queries to your server's zone, and GitHub and the subscription host see your server's IP,
not yours. If such a fetch fails while connected, it is not retried outside
the tunnel. While disconnected there is no tunnel, so these requests go out
directly and those hosts see your real IP. The APK download itself (after
you tap Update), resolver scans and the network test always go out directly: on Android the
app is excluded from its own VPN so the tunnel's DNS queries don't loop
back through it.

## Subscription links are bearer credentials

A subscription link is a bearer credential for your server: anyone who has
the link can fetch your servers and use the server. Never publish or share
it. The subscription file on the server has a long random name that is hard
to guess, and rotating the server key also renames the file, so a leaked
link stops working. If a link leaks, rotate the server key.

## Sharing over a hotspot is off by default

If you turn on **Share connection**, other devices on your phone's hotspot or
Wi-Fi can use your tunnel through a proxy port. Only devices on that local
network can reach it (never the mobile-data or VPN side), and a password is
always required. Anyone you give the password or QR code to can use your
server through your phone, and on a shared Wi-Fi network other people on it
can see that the port is open. The app keeps no list of shared devices.

## The internal proxy is locked per session

The proxy the app runs on your phone for the tunnel gets a fresh random
username, password, and port every session. Another app on the phone cannot
find it or use it to send traffic through your tunnel.

## What is stored on your phone

Your server list and keys are stored only on your device; nothing is
uploaded anywhere. If someone takes your phone and can unlock it, they
can read them — the same as with any VPN app.

Nothing of Unbar's is included in Android backups or in a transfer to a new
phone. The app remembers working resolvers per network; a network is named
only by a keyed hash (a random key made on your phone that never leaves it),
never by its carrier code, gateway, or Wi-Fi name, so the stored names
can't be turned back into networks.

## Diagnostic logs

Diagnostic logs are **off by default** and stored only on your phone. They
are never uploaded anywhere. When they are on, they do not record the
destinations of your traffic.

## Updates are hash-checked

Before an update is installed, the app verifies the downloaded APK
against the SHA-256 published with the release. A download with no
published hash, or one whose hash does not match, is refused.

## Permissions

The app asks only for what the tunnel needs: internet and network state,
camera (only to scan a config QR code), a foreground service (to keep the
tunnel alive), notifications (to show connection status), an optional
battery-optimization exemption (for connection stability), and viewing
installed apps (only for per-app routing on Android).
