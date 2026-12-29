# RTPQUEUE-V1

Fabric client mod for Minecraft 1.21.11 (Java 21).

## Controls
- **R** — Start the scan and send `/rtpqueue`.
- **P** — Stop scanning.
- **O** — Open settings and the item index.

## Scan flow
The client reads yellow-formatted player names from game chat, sends `/invsee <name>`, and checks the server-provided container slots for selected items. If no selected item is found, it closes the container and requests the next queue entry. If an item is found, scanning stops and the inventory screen remains open.

A small overlay beside the crosshair lists names seen during the current scan.

## Requirements and limitations
The server must permit `/rtpqueue` and `/invsee`, and must send the viewed inventory contents to the client. This mod does not bypass server permissions or expose inventories hidden by the server.

## Build
Requires JDK 21. Run `gradle build`; the JAR is written to `build/libs/`. GitHub Actions uploads the build as a workflow artifact.
