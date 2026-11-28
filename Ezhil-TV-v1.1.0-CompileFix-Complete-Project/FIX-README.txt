Ezhil TV v1.1.0 compile fix (two Java files only)

Replace both Java files inside the repository at:
Ezhil-TV-PIJIN-v1.1.0-Touch-and-Offline-Downloads-Complete/ElilTV-PIJIN-v110/app/src/main/java/com/example/einthusantv/

Files: OfflineLibrary.java, TouchHomeActivity.java

No workflow changes. Run existing v1.1.0 workflow on main after committing.

Fixes:
1. Remove unsupported DummyDataSource.Factory from offline-only cache source.
2. Rename duplicate offline Intent local variable to offlinePlaybackIntent.
