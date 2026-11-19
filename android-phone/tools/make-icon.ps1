# Builds the phone launcher icon from the desktop logo.
#
# The desktop app ships a single logo (three interlocking rings, green / yellow
# / red on transparency). The phone icon below places exactly that artwork on
# the same dark surface the overlay uses, so both versions carry one identity.
#
# Usage: powershell -ExecutionPolicy Bypass -File tools/make-icon.ps1

$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Drawing

$root = Split-Path -Parent $PSScriptRoot
$source = "D:\work\CleanMeter\target\desktop\src\main\resources\imgs\logo.png"
$target = Join-Path $root "res\drawable\ic_launcher.png"

if (-not (Test-Path $source)) {
    throw "Desktop logo not found: $source"
}

$size = 512
$bitmap = New-Object System.Drawing.Bitmap $size, $size, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$graphics = [System.Drawing.Graphics]::FromImage($bitmap)
$graphics.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
$graphics.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
$graphics.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
$graphics.CompositingQuality = [System.Drawing.Drawing2D.CompositingQuality]::HighQuality
$graphics.Clear([System.Drawing.Color]::Transparent)

function New-RoundedPath([float]$x, [float]$y, [float]$w, [float]$h, [float]$r) {
    $path = New-Object System.Drawing.Drawing2D.GraphicsPath
    $d = $r * 2
    $path.AddArc($x, $y, $d, $d, 180, 90)
    $path.AddArc($x + $w - $d, $y, $d, $d, 270, 90)
    $path.AddArc($x + $w - $d, $y + $h - $d, $d, $d, 0, 90)
    $path.AddArc($x, $y + $h - $d, $d, $d, 90, 90)
    $path.CloseFigure()
    return $path
}

# --- Surface: the overlay's midnight gradient ------------------------------
$inset = 14
$surface = New-RoundedPath $inset $inset ($size - $inset * 2) ($size - $inset * 2) 112
$brush = New-Object System.Drawing.Drawing2D.LinearGradientBrush(
        (New-Object System.Drawing.PointF(0, 0)),
        (New-Object System.Drawing.PointF($size, $size)),
        [System.Drawing.Color]::FromArgb(255, 14, 17, 22),
        [System.Drawing.Color]::FromArgb(255, 26, 34, 48))
$graphics.FillPath($brush, $surface)

$border = New-Object System.Drawing.Pen ([System.Drawing.Color]::FromArgb(51, 255, 255, 255)), 2
$graphics.DrawPath($border, $surface)

# --- Artwork: the three desktop rings, centred in the safe zone ------------
$logo = [System.Drawing.Image]::FromFile($source)
$art = 360
$left = [int](($size - $art) / 2)
$top = [int](($size - $art) / 2)
$graphics.DrawImage($logo, $left, $top, $art, $art)

$logo.Dispose()
$brush.Dispose()
$border.Dispose()
$surface.Dispose()
$graphics.Dispose()

$directory = Split-Path -Parent $target
if (-not (Test-Path $directory)) {
    New-Item -ItemType Directory -Path $directory | Out-Null
}
$bitmap.Save($target, [System.Drawing.Imaging.ImageFormat]::Png)
$bitmap.Dispose()

Write-Host "Wrote $target ($size x $size)"
