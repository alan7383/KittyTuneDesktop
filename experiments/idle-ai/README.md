# Idle AI sampler regression

Baseline: nucleus-v2 d12139aa75bfa398ed20360247de06064f4cadb3.

The stream sampler cached isDetectionWanted but used it only to gate model warm-up. With badge and auto-skip disabled, a model left loaded from an earlier use still received progressive inference requests. AudioEngine resets the global verdict on every new track, so the old final-verdict fast path does not reliably prevent that work. The sampler also allocated a 705,600-byte collection buffer in every constructor, including disabled sessions.

The fix gates streaming collection and seek notification on the cached preference and prepares/releases its collection buffer with preferences/track preparation, outside ordinary PCM processing. Enabled detection keeps the existing buffer size and checkpoint schedule.

## Measurements

Windows x64, Temurin 21.0.12.1. Five excluded allocation warmups, then eight alternating AB/BA pairs. Each constructor sample retains 32 processor instances and reads the calling thread's allocation counter through ThreadMXBean. Both modes compile the actual processor and BaseAudioProcessor sources; the manager and preference store are lightweight test doubles.

Each stream trial feeds the same 65 seconds of virtual 44.1 kHz stereo PCM into the actual processor. Every output chunk is compared byte-for-byte with its input.

| Metric | Before (all eight trials) | After (all eight trials) |
|---|---:|---:|
| Allocated bytes per disabled constructor | 705,740 | 140 |
| Analysis requests, disabled with model loaded | 6 | 0 |
| PCM payload bytes copied into those requests | 4,233,600 | 0 |

Enabled badge-only and auto-skip-only cases, at both 1-second and 4-second windows, retain six identical checkpoint payloads. Additional assertions cover seeks, disabling/re-enabling on track preparation, cold-model warm-up, a final verdict, AI confirmation, upfront analysis and unchanged PCM.

The test failed on the original code because disabled sampling still submitted six requests. baseline-results.json contains that pre-fix run; results.json contains the passing run.

These are sampler allocations and request counts. The inference sink is a test double: no neural model is run, and these figures are not an inference-speed or whole-app CPU/RAM benchmark. The 705,600-byte buffer saving applies per sampler; it is not a measured working-set reduction. The real-manager regression in AiDetectionManagerTest uses the existing synthetic ONNX fixture and is left to full project CI.

## Reproduce

JDK 21+ and Python 3:

    python experiments/idle-ai/run.py

Sources and fresh raw results are generated under build/. No installed player, user profile, audio device or model download is used.
