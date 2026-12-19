# Every branded image the project ships is derived here from one file: assets/ariya_logo.png.
# Nothing is redrawn, recoloured or cropped - each output is the whole logo, scaled uniformly onto
# a square canvas, with the original alpha kept except where a platform forbids transparency (the
# Play Store icon, which is laid on the same background colour the adaptive launcher icon uses).
#
# Usage:  powershell -NoProfile -ExecutionPolicy Bypass -File scripts\make-brand-assets.ps1
# Android's mipmap-* launcher layers are WebP, which this script cannot encode; they already carry
# the same artwork, so they are left alone rather than replaced with a worse copy.
param(
    [string]$Source = "assets\ariya_logo.png"
)

Add-Type -AssemblyName System.Drawing

$root = (Get-Location).Path
$logo = [System.Drawing.Bitmap]::FromFile((Join-Path $root $Source))

function Get-ScaledPng([System.Drawing.Image]$image, [int]$size) {
    $bmp = New-Object System.Drawing.Bitmap($size, $size, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.CompositingMode = [System.Drawing.Drawing2D.CompositingMode]::SourceCopy
    $g.CompositingQuality = [System.Drawing.Drawing2D.CompositingQuality]::HighQuality
    $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
    $g.DrawImage($image, (New-Object System.Drawing.Rectangle(0, 0, $size, $size)))
    $g.Dispose()
    $stream = New-Object System.IO.MemoryStream
    $bmp.Save($stream, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
    return , ($stream.ToArray())
}

function Get-MattedPng([System.Drawing.Image]$image, [int]$size, [double]$fraction) {
    $bmp = New-Object System.Drawing.Bitmap($size, $size, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    # #0B1020, the colour values/ic_launcher_background.xml declares.
    $g.Clear([System.Drawing.Color]::FromArgb(11, 16, 32))
    $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
    $draw = [int][Math]::Round($size * $fraction)
    $pad = [int][Math]::Round(($size - $draw) / 2)
    $g.DrawImage($image, (New-Object System.Drawing.Rectangle($pad, $pad, $draw, $draw)))
    $g.Dispose()
    $stream = New-Object System.IO.MemoryStream
    $bmp.Save($stream, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
    return , ($stream.ToArray())
}

function Write-Asset([byte[]]$bytes, [string]$relativePath) {
    $path = Join-Path $root $relativePath
    New-Item -ItemType Directory -Force -Path (Split-Path $path) | Out-Null
    [System.IO.File]::WriteAllBytes($path, $bytes)
    Write-Host ("{0}  {1} bytes" -f $relativePath, $bytes.Length)
}

# Every length in an ICNS is big-endian; BinaryWriter writes little-endian, so the words are flipped
# here rather than at each call site. Getting this wrong leaves a file whose chunks all report
# absurd lengths, which macOS rejects.
function Get-BigEndianBytes([uint32]$value) {
    $bytes = [System.BitConverter]::GetBytes($value)
    [Array]::Reverse($bytes)
    return ,$bytes
}

# --- Desktop: Windows .ico, macOS .icns, Linux .png, and the in-app window/taskbar icon ---------

# ICO with PNG-compressed frames (Vista and later). 256 is the largest the format addresses.
$icoSizes = @(16, 24, 32, 48, 64, 128, 256)
$frames = @()
foreach ($size in $icoSizes) { $frames += , (Get-ScaledPng $logo $size) }

$ico = New-Object System.IO.MemoryStream
$writer = New-Object System.IO.BinaryWriter($ico)
$writer.Write([uint16]0)
$writer.Write([uint16]1)
$writer.Write([uint16]$icoSizes.Count)
$offset = 6 + 16 * $icoSizes.Count
for ($i = 0; $i -lt $icoSizes.Count; $i++) {
    $size = $icoSizes[$i]
    # A zero byte in the width/height fields is how the format spells 256.
    $writer.Write([byte]$(if ($size -ge 256) { 0 } else { $size }))
    $writer.Write([byte]$(if ($size -ge 256) { 0 } else { $size }))
    $writer.Write([byte]0)
    $writer.Write([byte]0)
    $writer.Write([uint16]1)
    $writer.Write([uint16]32)
    $writer.Write([uint32]$frames[$i].Length)
    $writer.Write([uint32]$offset)
    $offset += $frames[$i].Length
}
foreach ($frame in $frames) { $writer.Write($frame) }
$writer.Flush()
Write-Asset $ico.ToArray() "desktop\packaging\icons\AppIcon.ico"

# ICNS: a container of PNG chunks, which macOS 10.7 and later reads directly.
$icnsChunks = @("ic07", 128, "ic08", 256, "ic09", 512, "ic10", 1024, "ic11", 32, "ic12", 64, "ic13", 256, "ic14", 512)
$body = New-Object System.IO.MemoryStream
$bodyWriter = New-Object System.IO.BinaryWriter($body)
for ($i = 0; $i -lt $icnsChunks.Count; $i += 2) {
    $png = Get-ScaledPng $logo ([int]$icnsChunks[$i + 1])
    $bodyWriter.Write([System.Text.Encoding]::ASCII.GetBytes($icnsChunks[$i]))
    $bodyWriter.Write((Get-BigEndianBytes ($png.Length + 8)))
    $bodyWriter.Write($png)
}
$bodyWriter.Flush()
$payload = $body.ToArray()

$icns = New-Object System.IO.MemoryStream
$icnsWriter = New-Object System.IO.BinaryWriter($icns)
$icnsWriter.Write([System.Text.Encoding]::ASCII.GetBytes("icns"))
$icnsWriter.Write((Get-BigEndianBytes ($payload.Length + 8)))
$icnsWriter.Write($payload)
$icnsWriter.Flush()
Write-Asset $icns.ToArray() "desktop\packaging\icons\AppIcon.icns"

Write-Asset (Get-ScaledPng $logo 512) "desktop\packaging\icons\AppIcon.png"
Write-Asset (Get-ScaledPng $logo 256) "desktop\src\main\composeResources\drawable\logo.png"
Write-Asset (Get-ScaledPng $logo 256) "ariya\src\commonMain\composeResources\drawable\ic_logo.png"

# --- Android TV: the mark inside the Leanback banner, on transparent ----------------------------

# The banner is a layer-list that insets the mark to 132dp of a 320x180dp card. A <bitmap> is drawn
# at its intrinsic size and clipped rather than being scaled to those bounds, so the file has to
# carry its own density: in drawable-xhdpi, 264 px reads as exactly 132dp and the framework scales
# it from there on any other screen, which keeps the mark whole instead of showing its middle.
Write-Asset (Get-ScaledPng $logo 264) "app\src\tv\res\drawable-xhdpi\tv_banner_logo.png"

# --- Play Store listing: 512x512, opaque, on the launcher icon's own background colour ----------

Write-Asset (Get-MattedPng $logo 512 0.82) "app\src\main\ic_launcher-playstore.png"

$logo.Dispose()
Write-Host "done - all variants derived from $Source"
