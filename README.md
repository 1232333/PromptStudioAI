# PromptStudio AI

Android AI prompt engineering studio. Describe the outcome you want in ordinary language; AI designs the prompt.

## On-device AI (new)
- Runtime: Google LiteRT-LM Android Kotlin API.
- Starter model: Qwen3-0.6B LiteRT-LM dynamic INT4 artifact (about 328 MiB).
- Model is downloaded on first use and stored in app-private storage; it is not bundled into the APK.
- After download, prompt generation can run locally without an internet connection.
- The first implementation uses the CPU backend for broad device compatibility. Performance varies by phone and thermal state.
- Model license: Apache-2.0. Model card: https://huggingface.co/litert-community/Qwen3-0.6B

## Cloud AI
The app also retains an OpenAI-compatible Chat Completions connection. Configure the base URL, model name and API key in Settings.

## Build APK
Open **Actions** → **Build PromptStudio AI APK** → **Run workflow**. When the run completes, download the **PromptStudioAI-debug-apk** artifact.

## Notes
This is an early local-inference integration. It has not yet been verified on the user's OPPO device. The model download requires internet once; local inference afterward does not. It is not a training or fine-tuning feature. Do not commit API keys.
