# third_party

Code from other projects that we compile into the app. Do not edit it: to change a version,
check out another tag in the submodule, commit it and update the notes below.

## llama.cpp

- What: the llama.cpp inference engine, used to run the embedding model on the phone.
- Source: https://github.com/ggml-org/llama.cpp, official release tag `v1.1.1`
  (published 2026-12-04), included as a Git submodule pinned to commit
  `1579b02545274244eb159d204218d8dfab37baf0`.
- Getting it: clone with `git clone --recurse-submodules <url>`, or run
  `git submodule update --init` in an existing clone.
- License: MIT (see `llama.cpp/LICENSE`).
- Why this version: it contains the `gemma-embedding2` architecture that our model needs
  (`src/models/gemma-embedding2.cpp`). Older copies, such as the one used by the
  speech-android project, do not.
- Size: about 206 MB, 4,895 files. Most of it (tools, docs, tests, Python scripts) is not used by
  our build, which only compiles `ggml/`, `src/`, `include/` and `common/`.

## The embedding model (not stored here)

The model file is large and is downloaded, not committed:

- Repository: https://huggingface.co/unsloth/embeddinggemma-2-GGUF
  (pinned commit `031f0d4b35536f69ab3509d4893c923264fcf253`, license Apache-2.0)
- File: `embeddinggemma-2-UD-Q4_K_XL.gguf`
- Size: 175,673,856 bytes
- SHA-256: `ea905fd08e8061db77a0031cbb5096d459d7cfd2bdd0ad2ba66e483f16719493`
