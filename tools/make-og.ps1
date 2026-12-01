# Builds app\assets\og-image.png (1200x630) - the preview image KakaoTalk and others show for the link.
# Texts live in og-text.json (UTF-8) so this script can stay ASCII for Windows PowerShell 5.1.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$root = Split-Path -Parent $PSScriptRoot
$t = [IO.File]::ReadAllText((Join-Path $PSScriptRoot 'og-text.json'), [Text.Encoding]::UTF8) | ConvertFrom-Json
$out = Join-Path $root 'app\assets\og-image.png'

$W = 1200; $H = 630; $band = 22
$navy = [Drawing.Color]::FromArgb(30, 42, 67)
$gold = [Drawing.Color]::FromArgb(192, 152, 86)
$goldInk = [Drawing.Color]::FromArgb(152, 102, 26)
$ink = [Drawing.Color]::FromArgb(16, 28, 56)
$sub = [Drawing.Color]::FromArgb(104, 112, 132)

$bmp = New-Object Drawing.Bitmap $W, $H
$g = [Drawing.Graphics]::FromImage($bmp)
$g.SmoothingMode = [Drawing.Drawing2D.SmoothingMode]::AntiAlias
$g.InterpolationMode = [Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
$g.PixelOffsetMode = [Drawing.Drawing2D.PixelOffsetMode]::HighQuality
$g.CompositingQuality = [Drawing.Drawing2D.CompositingQuality]::AssumeLinear
$g.TextRenderingHint = [Drawing.Text.TextRenderingHint]::AntiAlias
$g.Clear([Drawing.Color]::White)

# Bottom band: navy like the chart's header row, gold like its Sunday column
$g.FillRectangle((New-Object Drawing.SolidBrush $navy), 0, $H - $band, $W, $band)
$g.FillRectangle((New-Object Drawing.SolidBrush $gold), $W - 200, $H - $band, 200, $band)

# Church logo on the left
$logo = [Drawing.Image]::FromFile((Join-Path $root 'app\assets\logo_full.png'))
$lh = 372; $lw = [int]($logo.Width * $lh / $logo.Height)
$lx = 92; $ly = [int](($H - $band - $lh) / 2)
$g.DrawImage($logo, $lx, $ly, $lw, $lh)
$logo.Dispose()

# Thin divider
$x = $lx + $lw + 58
$g.FillRectangle((New-Object Drawing.SolidBrush ([Drawing.Color]::FromArgb(232, 224, 209))), $x, 150, 2, $H - $band - 300)
$x += 46
$maxW = $W - $x - 56

function New-FitFont([string]$family, [float]$size, [Drawing.FontStyle]$style, [string]$text) {
  while ($true) {
    $f = New-Object Drawing.Font($family, $size, $style, [Drawing.GraphicsUnit]::Pixel)
    $w = $g.MeasureString($text, $f, 4000, [Drawing.StringFormat]::GenericTypographic).Width
    if ($w -le $maxW -or $size -le 12) { return $f }
    $f.Dispose(); $size -= 1
  }
}
$fmt = [Drawing.StringFormat]::GenericTypographic
$fEye = New-FitFont 'Malgun Gothic' 27 ([Drawing.FontStyle]::Bold) $t.eyebrow
$fTitle = New-FitFont 'Batang' 96 ([Drawing.FontStyle]::Bold) $t.title
$fSub = New-FitFont 'Malgun Gothic' 29 ([Drawing.FontStyle]::Regular) $t.sub
$fPill = New-Object Drawing.Font('Malgun Gothic', 22, [Drawing.FontStyle]::Bold, [Drawing.GraphicsUnit]::Pixel)

$y = 170
$g.DrawString($t.eyebrow, $fEye, (New-Object Drawing.SolidBrush $goldInk), $x, $y, $fmt)
$y += 52
$g.DrawString($t.title, $fTitle, (New-Object Drawing.SolidBrush $ink), $x - 4, $y, $fmt)
$y += 124
$g.DrawString($t.sub, $fSub, (New-Object Drawing.SolidBrush $sub), $x, $y, $fmt)
$y += 62

# Navy pill
$pw = $g.MeasureString($t.pill, $fPill, 4000, $fmt).Width + 40
$ph = 46
$path = New-Object Drawing.Drawing2D.GraphicsPath
$r = $ph
$path.AddArc($x, $y, $r, $r, 90, 180)
$path.AddArc($x + $pw - $r, $y, $r, $r, 270, 180)
$path.CloseFigure()
$g.FillPath((New-Object Drawing.SolidBrush $navy), $path)
$g.DrawString($t.pill, $fPill, (New-Object Drawing.SolidBrush ([Drawing.Color]::White)), $x + 20, $y + 10, $fmt)

$g.Dispose()
$bmp.Save($out, [Drawing.Imaging.ImageFormat]::Png)
$bmp.Dispose()
Write-Output ("saved {0} ({1:N1} KB)" -f $out, ((Get-Item $out).Length / 1KB))
