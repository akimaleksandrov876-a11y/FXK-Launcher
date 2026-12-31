# Build the optional Windows app image after building fxk-skins-mod and running visualJar.
# The launcher works without inference files; provide both -Model and -RuntimeZip for offline chat.
param(
    [string]$JavaHome=$env:JAVA_HOME,
    [string]$Destination=(Join-Path $PSScriptRoot '..\build\FXK-Orbit-2\PC'),
    [string]$Model,
    [string]$RuntimeZip
)
$ErrorActionPreference='Stop'
$root=(Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$build=Join-Path $root 'fxk-orbit-mod\build'
$jpackage=Join-Path $JavaHome 'bin\jpackage.exe'
$stage=Join-Path $build ('pc-'+[Guid]::NewGuid().ToString('N'))
if (!(Test-Path $jpackage)) {throw 'Set JAVA_HOME to a Windows x64 JDK 21 installation'}
if (!!$Model -ne !!$RuntimeZip) {throw 'Pass both -Model and -RuntimeZip'}
function Verify([string]$file,[string]$expected) {
    if ((Get-FileHash -Algorithm SHA256 -LiteralPath $file).Hash -ne $expected) {throw "Unexpected hash: $file"}
}
if ($Model) {
    $weights=@{
        'Qwen3-1.7B-Q4_K_M.gguf'='b139949c5bd74937ad8ed8c8cf3d9ffb1e99c866c823204dc42c0d91fa181897'
        'Qwen3-0.6B-Q8_0.gguf'='9465e63a22add5354d9bb4b99e90117043c7124007664907259bd16d043bb031'
    }
    $name=Split-Path -Leaf $Model
    if (!$weights.ContainsKey($name)) {throw 'Unsupported weights'}
    Verify $Model $weights[$name]
    Verify $RuntimeZip 'afcdf0b07663df5b8486758143a9304939f077851f4de97d06a8588f3ea35742'
}
function Icon([string]$file) {
    Add-Type -AssemblyName System.Drawing
    $img=[Drawing.Bitmap]::new(256,256)
    $g=[Drawing.Graphics]::FromImage($img)
    $g.SmoothingMode='AntiAlias'
    $g.TranslateTransform(128,128)
    $g.RotateTransform(-32)
    $brush=[Drawing.Drawing2D.LinearGradientBrush]::new([Drawing.Point]::new(0,-84),[Drawing.Point]::new(0,84),[Drawing.Color]::FromArgb(224,213,255),[Drawing.Color]::FromArgb(103,65,213))
    $pen=[Drawing.Pen]::new([Drawing.Color]::FromArgb(239,233,255),12)
    $g.DrawEllipse($pen,-119,-32,238,64)
    $g.FillEllipse($brush,-84,-84,168,168)
    $g.DrawArc($pen,-119,-32,238,64,0,180)
    $g.FillEllipse([Drawing.Brushes]::White,91,-67,23,23)
    $data=[IO.MemoryStream]::new()
    $img.Save($data,[Drawing.Imaging.ImageFormat]::Png)
    $out=[IO.BinaryWriter]::new([IO.File]::Create($file))
    try {
        $out.Write([byte[]]@(0,0,1,0,1,0,0,0,0,0,1,0,32,0))
        $out.Write([int]$data.Length)
        $out.Write([int]22)
        $out.Write($data.ToArray())
    } finally {
        $out.Dispose();$data.Dispose();$brush.Dispose();$pen.Dispose();$g.Dispose();$img.Dispose()
    }
}
New-Item -ItemType Directory -Force -Path $stage,"$Destination\mods","$Destination\alternative","$Destination\Park" | Out-Null
try {
    Icon "$stage\orbit.ico"
    & $jpackage --type app-image --name FXKlauncher --input "$build\park" --main-jar FXKlauncher.jar `
        --app-version 2.0.0 --vendor FXK --description 'FXK Visual Orbit' --icon "$stage\orbit.ico" `
        --add-modules 'java.base,java.desktop,java.sql,jdk.httpserver,jdk.charsets,jdk.crypto.ec,jdk.localedata' `
        --java-options '-Xmx160m' --dest $stage
    if ($LASTEXITCODE) {throw "jpackage failed ($LASTEXITCODE)"}
    Copy-Item -Path "$stage\FXKlauncher\*" -Destination $Destination -Recurse -Force
    Copy-Item "$build\park\FXKlauncher.jar" $Destination -Force
    Copy-Item -LiteralPath "$build\distribution\FXKVisual-1.1.3-Orbit.jar","$root\fxk-skins-mod\build\libs\fxkskins-1.0.0.jar",
        "$root\app_pojavlauncher\src\main\assets\fxk\content\mods\fabric-api-0.119.4+1.21.4.jar" -Destination "$Destination\mods" -Force
    Copy-Item "$build\libs\fxkorbit-1.0.0.jar" "$Destination\alternative" -Force
    Copy-Item "$PSScriptRoot\licenses\*" "$Destination\Park" -Force
    Copy-Item "$PSScriptRoot\PC.md" "$Destination\README.md" -Force
    if ($Model) {
        Copy-Item -LiteralPath $Model -Destination "$Destination\Park\$name" -Force
        Copy-Item -LiteralPath $RuntimeZip -Destination "$Destination\Park\llama-cpu.zip" -Force
    }
    Write-Output "FXKlauncher app image: $Destination"
} finally {Remove-Item -LiteralPath $stage -Recurse -Force}
