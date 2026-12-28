# The I2P router in a tab

The Java I2P router 2.14.1, as the I2P project ships it, run by `orivon-jvm-wasm`. Its console shows in the page.

```bash
./fetch.sh          # makes ./i2p out of the I2P project's container image, every file checked (needs docker, python3, a javac)
npm install && npx orivon-sdk build
```

`notes/i2p.md` of the repository says what the router asks of a system and what was measured.

The folder `i2p` ships with the site (`"files"`) and is read-only there. The router
keeps its own in `i2p-data`, the site's private files.

| To run it | |
|---|---|
| `host.sh` | On the WASIX host in Node |
| `tab/tab.mjs` | The built site in headless Chromium, with this computer's network and a folder in place of Orivon's |
| `testnet.py` | A private network of desktop routers, for a machine that cannot reach the public one |
| `wire.sh` | Addresses for that network that Orivon counts as the internet, on this computer alone |
| `proof.mjs` | Whether a running router works: peers, tunnels, a page through its proxy |
| `start-cost.mjs` | What a start costs in processor time and memory, until the console and until a page |
| `reopen.mjs` | A tab closed in the middle of a write, again and again: the router is still itself |
| `watch.mjs` | The same each five minutes, with its memory, processor time and threads |

## What the person is asked, and why

| Asked | Why, as the person would read it |
|---|---|
| Connect to any computer on the internet (TCP) | An I2P router talks to thousands of other people's routers, at addresses nobody knows in advance. |
| Send UDP to any computer on the internet | Most links between routers, and setting the router's clock, are UDP. |
| Accept UDP from the internet on one port from 9000 to 31000 | Other routers answer and reach yours there; the router picks the port once. |
| Accept TCP from the internet on one port from 9000 to 31000 | The same port for routers that reach yours by TCP. |
| Serve this computer on port 7657 | The router's own console, which this page shows. |
| Serve this computer on port 4444 | The HTTP proxy through which `.i2p` sites are read. |
| Keep files | The router's identity, the routers it knows and your settings, so that it starts again where it stopped. |
| Up to 1 GiB of memory | Java's heap holds up to 512 MB. |

## Settings (`config/`)

`fetch.sh` lays them over the install; a new router copies them into its own folder and its console changes them there.

The console sends `X-Frame-Options: SAMEORIGIN` and `Content-Security-Policy: ... frame-ancestors 'self'`, which stop an
`<iframe>` of another origin; `routerconsole.disableXFrame=true` removes both. The plugin shows the page in a
`<webview>`, which they do not stop, so they stay on. What does stop it is the console's check of the `Host` header: the
frame asks as `app.localhost`, hence `routerconsole.allowedHosts=app.localhost`.

A tab closes without a word to the router. `start/Start.java`, `"single"` and the last lines of `config/router.config` are
there for that; `notes/i2p.md` of the repository says what goes wrong without each.

## Testing

```bash
# 60 routers and 240 silent ones known to all, for something near a real start: --routers 60 --floodfills 8 --known 240
python3 -I testnet.py --base i2p --work /tmp/tn --java "$DESKTOP_JAVA/bin/java" --join /tmp/me   # where reseeding is blocked
(cd i2p && "$DESKTOP_JAVA/bin/java" -Di2p.dir.base="$PWD" -Di2p.dir.config=/tmp/me -jar start.jar)
# or our Java: ./host.sh <dist> i2p <root>, with /tmp/me copied to <root>/data
# or the tab:  node tab/tab.mjs dist <folder>, with /tmp/me copied to <folder>/i2p-data
node proof.mjs --site <address testnet.py printed> --expect "orivon-jvm i2p testnet page"
```

`jbigi/build.sh` builds I2P's big-number library for the kit.
