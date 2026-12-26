# Chess Coach

Android overlay that reads the chess board in any app and draws the best moves and threats on top of it. Fully offline.
For bot games, puzzles and study. Using an engine in games against other people is cheating.

* Engine: [Stockfish 16](https://github.com/official-stockfish/Stockfish/tree/sf_16), unmodified, GPL v3, run as a separate process. The build downloads it from the official release.
* Human level moves: [Maia](https://github.com/CSSLab/maia-chess) networks for 1100 to 1900, GPL v3, see `MAIA-LICENSE`, repacked into `assets/maia-*.bin` and run by `core/Maia.java`.
* Piece recognition model: [fenshot](https://github.com/scoriiu/fenshot), MIT, see `FENSHOT-LICENSE`.
* Every push to this branch builds the APK and tests it on an emulator. Results land on the `chess-coach-build` branch.
