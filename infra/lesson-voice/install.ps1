$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
Set-Location -LiteralPath $projectRoot
python -m venv .venv-lesson-voice
if ($LASTEXITCODE -ne 0) { throw 'Unable to create the Python environment.' }
$python = Join-Path $projectRoot '.venv-lesson-voice/Scripts/python.exe'
& $python -m pip install torch --index-url https://download.pytorch.org/whl/cpu
if ($LASTEXITCODE -ne 0) { throw 'Unable to install PyTorch.' }
& $python -m pip install 'transformers==5.19.0' 'faster-whisper==1.2.1' 'google-genai==3.12.0' soundfile huggingface_hub
if ($LASTEXITCODE -ne 0) { throw 'Unable to install voice dependencies.' }
& $python -c "from huggingface_hub import snapshot_download; snapshot_download('oddadmix/tiny-voca-persian', revision='1de559f77a885fc5534a07c415dcb109e08f31db', local_dir='tmp/lesson-voice/model', allow_patterns=['code/*','tiny-voca-persian.pt','LICENSE','README.md']); snapshot_download('mehdi-hf/persian-g2p-tiny', revision='3f6994c82e52628fe948102a7009d281fc9aa99d', local_dir='tmp/lesson-voice/g2p', ignore_patterns=['*.png']); snapshot_download('Systran/faster-whisper-tiny', revision='d90ca5fe260221311c53c58e660288d3deb8d356', local_dir='tmp/lesson-voice/asr')"
if ($LASTEXITCODE -ne 0) { throw 'Unable to download voice models.' }
