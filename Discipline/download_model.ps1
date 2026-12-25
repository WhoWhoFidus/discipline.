$ErrorActionPreference = 'Stop'
$assets = Join-Path $PSScriptRoot 'app/src/main/assets'
New-Item -ItemType Directory -Force -Path $assets | Out-Null
$model = Join-Path $assets 'pose_landmarker_lite.task'
$url = 'https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/1/pose_landmarker_lite.task'
Invoke-WebRequest -Uri $url -OutFile $model
Write-Host "Model downloaded: $model"
