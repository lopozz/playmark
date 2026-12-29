# Note for the next working session

Written 2026-12-06. The pipeline works end to end on the emulator. What is left to understand is
the embedding calculation.

## Focus

**The bottleneck is the embedding calculation. Verify its speed on a real phone, and understand
where the memory is used.**

## What is known (emulator only; x86_64 build with baseline instructions)

For the 10-minute test video (122 sentences, 120 windows, 52 ideas) the full run took about
270 s:

| Step | Time |
|---|---|
| Captions | about 6 s |
| Chapters and ideas (saved Gemini answers) | about 0 s |
| Embedding model load | about 1.1 s |
| 120 transcript windows | about 225 s (about 1.9 s each) |
| 52 idea descriptions and reference groups | about 37 s (about 0.7 s each) |
| Notes | about 0.1 s |

The first text after loading the model is slower (about 1.7 s: warm-up).

Memory of the whole app:

| Moment | Memory |
|---|---|
| Before loading the model | about 215 MB |
| After loading the model | about 478 MB (+263 MB, although the file is 176 MB: about 87 MB not explained) |
| After computing 3 vectors | about 487 MB (+9 MB) |
| Highest point | 510 to 529 MB |

The arm64 build compiles but **has never run anywhere**. The speed on a real phone is unknown.

## To do

1. **Real phone.** Needs the phone connected with USB debugging on.
   - Install the debug app.
   - Copy the model into the app's `files/models/` (with `adb push`, then `run-as`). The file is in
     the Hugging Face cache:
     `~/.cache/huggingface/hub/models--unsloth--embeddinggemma-2-GGUF/snapshots/031f0d4b35536f69ab3509d4893c923264fcf253/embeddinggemma-2-UD-Q4_K_XL.gguf`
     (SHA-256 in `third_party/README.md`).
   - Copy the saved Gemini answers (`files/llm-answers/`) from the emulator, so the test needs no
     key and no tokens.
   - Run **Full test (notes)** twice; the second run shows slowdown from heat. The screen reports
     the time of each step, the milliseconds per window and per idea, the device, and the peak
     memory. Copy the whole report.
2. **Memory: find where the +263 MB goes.** Nothing below has been tried yet.
   - Load the model with a smaller context (256 or 512 tokens instead of 1,024).
   - Turn off llama.cpp's weight repacking (`GGML_CPU_REPACK`).
   - Compare a release build with the debug build.
   - Split the Java memory from the native memory (`adb shell dumpsys meminfo`).
   - Remember that the model's mapped pages count in the figure but Android can take them back.
3. **Only if the phone is too slow.** Ideas not tried yet: several texts per run; a CPU build tuned
   for arm64 (the emulator build is deliberately basic); the number of threads (now 4); a shorter
   context; the `Q8_0` instead of the `Q4_K_XL` file.

## Where things are

- The emulator (`Pixel_9_Pro`) was closed. Its app data, with the model and the saved answers, is
  still there unless it is wiped or the app is uninstalled.
- `/tmp/queen-notes` has the 52 generated sample notes. It disappears when the computer restarts.
- `PipelineTestScreen.kt` is temporary. Its buttons: Native check, Embed test, Full test (notes).
- The guide, section 19, lists what is built and what is not.
