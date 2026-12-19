# ARIYA CONNECTION COMPATIBILITY REPORT

**Version:** 2.0.0 (Build 22)  
**Date:** 2026-12-19  
**Branch:** migration/neptune-1.2.0

## Connection Protocol

Ariya uses the Nostr-based "Together" protocol for cross-device connections. Device communication is encrypted end-to-end; public Nostr relays never see private credentials or authentication tokens.

## Connection Matrix

| Source → Target | Protocol | Status | Verification |
|-----------------|----------|--------|--------------|
| Android → Android | Nostr Together | IMPLEMENTED | Compile verified, runtime not tested |
| Android → Wear OS | Wearable Data Layer | IMPLEMENTED | Compile verified, runtime not tested |
| Android → Windows | Nostr Together | PARTIAL | Protocol shared, desktop client not implemented |
| Android → Android TV | Nostr Together | PARTIAL | Protocol shared, TV client not implemented |
| Windows → Android | Nostr Together | PARTIAL | Protocol shared, desktop client not implemented |
| iOS → Android | Nostr Together | BLOCKED | No iOS implementation exists |

## Connection Features

| Feature | Android Mobile | Android TV | Wear OS | Windows | macOS | Linux | iOS |
|---------|---------------|------------|---------|---------|-------|-------|-----|
| Device discovery | YES | YES | YES (Data Layer) | PARTIAL | NO | NO | NO |
| Device pairing | YES | YES | YES | PARTIAL | NO | NO | NO |
| Secure authentication | YES (Nostr) | YES (Nostr) | YES (Data Layer) | PARTIAL | NO | NO | NO |
| Connection status | YES | YES | YES | PARTIAL | NO | NO | NO |
| Playback sync | YES | YES | YES | PARTIAL | NO | NO | NO |
| Track metadata sync | YES | YES | YES | PARTIAL | NO | NO | NO |
| Play/pause sync | YES | YES | YES | PARTIAL | NO | NO | NO |
| Queue sync | YES | PARTIAL | NO | PARTIAL | NO | NO | NO |
| Device switching | YES | PARTIAL | NO | PARTIAL | NO | NO | NO |
| Reconnection | YES | YES | YES | PARTIAL | NO | NO | NO |
| Timeout handling | YES | YES | YES | PARTIAL | NO | NO | NO |
| Offline handling | YES | YES | YES | PARTIAL | NO | NO | NO |
| Duplicate-device handling | YES | PARTIAL | NO | PARTIAL | NO | NO | NO |
| Multi-device state mgmt | YES | PARTIAL | NO | PARTIAL | NO | NO | NO |

## Wear OS Data Layer Implementation

### Components

| Component | File | Status |
|-----------|------|--------|
| WearSyncManager | wear/sync/WearSyncManager.kt | IMPLEMENTED |
| WearPlaybackState | wear/sync/PlaybackData.kt | IMPLEMENTED |
| WearPrefs | wear/sync/WearPrefs.kt | IMPLEMENTED |
| WearDataLayerListenerService | wear/sync/WearDataLayerListenerService.kt | IMPLEMENTED |
| NowPlayingTileService | wear/tile/NowPlayingTileService.kt | IMPLEMENTED |
| NowPlayingComplicationService | wear/complication/NowPlayingComplicationService.kt | IMPLEMENTED |
| MainActivity | wear/MainActivity.kt | IMPLEMENTED |
| WearApp | wear/WearApp.kt | IMPLEMENTED |

### Data Layer Paths

| Path | Purpose | Direction |
|------|---------|-----------|
| /playback | Playback state synchronization | Phone → Watch |
| /control | Playback control commands | Watch → Phone |

### Control Actions

| Action | Description |
|--------|-------------|
| PLAY_PAUSE | Toggle play/pause |
| NEXT | Skip to next track |
| PREVIOUS | Skip to previous track |

## Security

- Private credentials and authentication tokens are NEVER transmitted through public Nostr relays
- Wear OS Data Layer uses Google Play services encrypted channel
- All sensitive data is encrypted before transmission
- Device identity uses Nostr public keys (not private keys)

## Runtime Verification Status

| Connection | Compile | Package | Install | Runtime |
|------------|---------|---------|---------|---------|
| Android → Android | PASS | PASS | NOT TESTED | NOT TESTED |
| Android → Wear OS | PASS | PENDING | NOT TESTED | NOT TESTED |
| Android → Windows | PARTIAL | NOT TESTED | NOT TESTED | NOT TESTED |
| Android → Android TV | PARTIAL | PENDING | NOT TESTED | NOT TESTED |
| Windows → Android | PARTIAL | NOT TESTED | NOT TESTED | NOT TESTED |
| iOS → Android | BLOCKED | BLOCKED | BLOCKED | BLOCKED |

## Genuine Blockers

1. **No iOS source code** - Cannot implement iOS-to-Android connections
2. **No desktop Nostr client** - Windows/macOS/Linux cannot participate in Together rooms
3. **No TV connection UI** - Android TV cannot discover or pair with other devices
4. **No runtime test hardware** - Cannot verify any connection at runtime
