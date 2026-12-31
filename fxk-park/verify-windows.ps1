param(
    [string]$Destination=(Join-Path $PSScriptRoot '..\build\FXK-Orbit-2\PC'),
    [switch]$Archive
)
$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$dir=(Resolve-Path -LiteralPath $Destination).Path
function Digest([IO.Stream]$s) {
    $hash=[Security.Cryptography.SHA256]::Create()
    try { return [BitConverter]::ToString($hash.ComputeHash($s)).Replace('-','').ToLowerInvariant() }
    finally { $hash.Dispose();$s.Dispose() }
}
function Entry([IO.Compression.ZipArchive]$zip,[string]$name) {
    $e=$zip.GetEntry($name)
    if (!$e) { throw "Missing archive entry: $name" }
    return Digest $e.Open()
}
function CheckEntry([string]$archive,[string]$path,[string]$reference) {
    $zip=[IO.Compression.ZipFile]::OpenRead("$dir\$archive")
    try {
        if ((Entry $zip $path) -ne (Digest ([IO.File]::OpenRead("$dir\$reference")))) { throw "Different $reference in $archive" }
    } finally {$zip.Dispose()}
}
$core='alternative\fxkorbit-1.0.0.jar'
CheckEntry 'mods\FXKVisual-1.1.3-Orbit.jar' 'META-INF/jars/fxkorbit-1.0.0.jar' $core
CheckEntry $core 'META-INF/fxk/FXKlauncher.jar' 'FXKlauncher.jar'
foreach($path in @('FXKlauncher.exe','app\FXKlauncher.cfg','runtime\bin\server\jvm.dll','README.md',
                    'mods\fxkskins-1.0.0.jar','mods\fabric-api-0.119.4+1.21.4.jar')) {
    if (!(Test-Path -LiteralPath "$dir\$path" -PathType Leaf)) {throw "Missing $path"}
}
if ((Digest ([IO.File]::OpenRead("$dir\app\FXKlauncher.jar"))) -ne (Digest ([IO.File]::OpenRead("$dir\FXKlauncher.jar")))) {
    throw 'The app image contains a different launcher'
}
$sums=[ordered]@{}
Get-ChildItem -LiteralPath $dir -File -Recurse -Force | Sort-Object FullName | ForEach-Object {
    $path=$_.FullName.Substring($dir.Length+1).Replace('\','/')
    if ($path.StartsWith('Park/.cpu-')) { throw 'Exit the running model before packaging.' }
    if ($path -ne 'SHA256SUMS.txt') {$sums[$path]=Digest ([IO.File]::OpenRead($_.FullName))}
}
if ($sums.Contains('Park/Qwen3-1.7B-Q4_K_M.gguf') -and $sums['Park/Qwen3-1.7B-Q4_K_M.gguf'] -ne 'b139949c5bd74937ad8ed8c8cf3d9ffb1e99c866c823204dc42c0d91fa181897') {throw 'Model digest mismatch'}
if ($sums.Contains('Park/llama-cpu.zip') -and $sums['Park/llama-cpu.zip'] -ne 'afcdf0b07663df5b8486758143a9304939f077851f4de97d06a8588f3ea35742') {throw 'Runtime digest mismatch'}
$sums.Keys | ForEach-Object {"$($sums[$_])  $_"} | Set-Content -LiteralPath "$dir\SHA256SUMS.txt" -Encoding Ascii
Write-Output "Verified FXKVisual -> Orbit -> FXKlauncher; $($sums.Count) PC files."
if ($Archive) {
    $output=Join-Path (Split-Path $dir -Parent) 'FXK-Orbit-Windows-x64.zip'
    $temp=$output+'.partial'
    if (Test-Path -LiteralPath $temp) { Remove-Item -LiteralPath $temp }
    # Windows PowerShell's CreateFromDirectory may write backslashes into ZIP member names.
    $prefix=(Split-Path -Leaf $dir)+'/'
    $sums['SHA256SUMS.txt']=Digest ([IO.File]::OpenRead("$dir\SHA256SUMS.txt"))
    $zip=[IO.Compression.ZipFile]::Open($temp,'Create')
    try {
        foreach ($path in $sums.Keys) {
            $compression=if ($path.EndsWith('.gguf') -or $path.EndsWith('.jar') -or $path.EndsWith('.zip')) {'NoCompression'} else {'Fastest'}
            [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip,"$dir\$path",$prefix+$path,$compression) | Out-Null
        }
    } finally { $zip.Dispose() }
    $zip=[IO.Compression.ZipFile]::OpenRead($temp)
    try {
        if ($zip.Entries.Count -ne $sums.Count) { throw 'Unexpected number of ZIP entries' }
        foreach ($path in $sums.Keys){
            $entry=$prefix+$path
            if ((Entry $zip $entry) -ne $sums[$path]) { throw "ZIP mismatch: $path" }
        }
    } finally { $zip.Dispose() }
    Move-Item -LiteralPath $temp -Destination $output -Force
    "$(Digest ([IO.File]::OpenRead($output)))  $(Split-Path -Leaf $output)" | Set-Content -Encoding Ascii -LiteralPath ($output+'.sha256')
    Write-Output "Verified archive: $output"
}
