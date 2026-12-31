$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
Set-Location -LiteralPath $projectRoot
$python = Join-Path $projectRoot '.venv-lesson-voice/Scripts/python.exe'
if (-not (Test-Path -LiteralPath $python)) { throw 'Run infra/lesson-voice/install.ps1 first.' }
& $python -m pip install 'diffusers==0.36.0' 'accelerate==1.12.0' pillow
if ($LASTEXITCODE -ne 0) { throw 'Unable to install image dependencies.' }
& $python -c "from huggingface_hub import snapshot_download; snapshot_download('nota-ai/bk-sdm-tiny', revision='0364108e53b7f7f4d2585e817a0b7a83dc261cfa', local_dir='tmp/lesson-image/model', allow_patterns=['*.json','*.txt','*.fp16.safetensors','README.md'], ignore_patterns=['*/.ipynb_checkpoints/*'])"
if ($LASTEXITCODE -ne 0) { throw 'Unable to download the image model.' }
