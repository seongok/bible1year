# Builds the logo assets and launcher icons from the church logo image.
# Usage: powershell -NoProfile -ExecutionPolicy Bypass -File make-images.ps1 -Logo <path to logo png>
param([Parameter(Mandatory = $true)][string]$Logo)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
Add-Type -ReferencedAssemblies System.Drawing -TypeDefinition @'
using System;
using System.Drawing;
using System.Drawing.Imaging;
using System.Drawing.Drawing2D;

public static class Img {
    static int C(double v) { return v < 0 ? 0 : (v > 255 ? 255 : (int)Math.Round(v)); }

    // White background -> transparent. The logo has two inks: olive #283818 (max contrast 231 in blue)
    // and yellow #E8E068 (max contrast 151 in blue). Solid ink stays fully opaque; only the
    // anti-aliased edges against white become partly transparent.
    public static Bitmap ColorToAlpha(Bitmap src, Rectangle r) {
        var dst = new Bitmap(r.Width, r.Height, PixelFormat.Format32bppArgb);
        for (int y = 0; y < r.Height; y++) {
            for (int x = 0; x < r.Width; x++) {
                Color c = src.GetPixel(r.X + x, r.Y + y);
                double d = Math.Max(255 - c.R, Math.Max(255 - c.G, 255 - c.B));
                bool yellow = (c.R + c.G) / 2.0 > 150 && c.B < c.R - 40;
                double a = Math.Min(1.0, d / (yellow ? 151.0 : 231.0));
                if (a < 0.02) { dst.SetPixel(x, y, Color.FromArgb(0, 0, 0, 0)); continue; }
                double fr = (c.R - (1 - a) * 255) / a, fg = (c.G - (1 - a) * 255) / a, fb = (c.B - (1 - a) * 255) / a;
                dst.SetPixel(x, y, Color.FromArgb(C(a * 255), C(fr), C(fg), C(fb)));
            }
        }
        return dst;
    }

    static Graphics HQ(Bitmap b) {
        var g = Graphics.FromImage(b);
        g.InterpolationMode = InterpolationMode.HighQualityBicubic;
        g.PixelOffsetMode = PixelOffsetMode.HighQuality;
        g.SmoothingMode = SmoothingMode.AntiAlias;
        g.CompositingQuality = CompositingQuality.AssumeLinear; // blend like browsers/launchers (no gamma step)
        return g;
    }

    static void DrawCentered(Graphics g, Bitmap mark, float cx, float cy, float h) {
        float w = h * mark.Width / mark.Height;
        using (var ia = new ImageAttributes()) {
            ia.SetWrapMode(WrapMode.TileFlipXY);
            g.DrawImage(mark, new Rectangle((int)Math.Round(cx - w / 2), (int)Math.Round(cy - h / 2), (int)Math.Round(w), (int)Math.Round(h)),
                0, 0, mark.Width, mark.Height, GraphicsUnit.Pixel, ia);
        }
    }

    // Adaptive icon foreground: 108dp canvas, mark kept well inside the 66dp safe circle.
    public static void Foreground(Bitmap mark, int px, string path) {
        using (var b = new Bitmap(px, px, PixelFormat.Format32bppArgb))
        using (var g = HQ(b)) {
            g.Clear(Color.Transparent);
            DrawCentered(g, mark, px / 2f, px / 2f, px * 50f / 108f);
            b.Save(path, ImageFormat.Png);
        }
    }

    // Legacy icon (Android 7.x): white rounded tile with the mark.
    public static void Legacy(Bitmap mark, int px, string path) {
        using (var b = new Bitmap(px, px, PixelFormat.Format32bppArgb))
        using (var g = HQ(b)) {
            g.Clear(Color.Transparent);
            float m = px * 2f / 48f, s = px - 2 * m, rad = s * 0.22f;
            using (var gp = new GraphicsPath()) {
                gp.AddArc(m, m, rad * 2, rad * 2, 180, 90);
                gp.AddArc(m + s - rad * 2, m, rad * 2, rad * 2, 270, 90);
                gp.AddArc(m + s - rad * 2, m + s - rad * 2, rad * 2, rad * 2, 0, 90);
                gp.AddArc(m, m + s - rad * 2, rad * 2, rad * 2, 90, 90);
                gp.CloseFigure();
                using (var br = new SolidBrush(Color.White)) g.FillPath(br, gp);
                using (var pen = new Pen(Color.FromArgb(40, 31, 43, 71), Math.Max(1f, px / 96f))) g.DrawPath(pen, gp);
            }
            DrawCentered(g, mark, px / 2f, px / 2f, px * 31f / 48f);
            b.Save(path, ImageFormat.Png);
        }
    }

    // Web/iPhone icons: opaque white square (iOS fills transparency with black), mark at `ratio` of the height.
    public static void Square(Bitmap mark, int px, float ratio, string path) {
        using (var b = new Bitmap(px, px, PixelFormat.Format32bppArgb))
        using (var g = HQ(b)) {
            g.Clear(Color.White);
            DrawCentered(g, mark, px / 2f, px / 2f, px * ratio);
            b.Save(path, ImageFormat.Png);
        }
    }

    public static void Save(Bitmap b, string path) { b.Save(path, ImageFormat.Png); }
}
'@

$root = Split-Path -Parent $PSScriptRoot
$assets = Join-Path $root 'app\assets'
$res = Join-Path $root 'app\res'
New-Item -ItemType Directory -Force $assets | Out-Null

$src = New-Object Drawing.Bitmap $Logo
# Regions measured from the 551x499 logo: mark y26-261 x188-357, Korean name y311-373 x93-452,
# rule y387-388, English name y398-413.
$markTight = [Img]::ColorToAlpha($src, (New-Object Drawing.Rectangle 186, 24, 174, 240))
$markPad   = [Img]::ColorToAlpha($src, (New-Object Drawing.Rectangle 180, 18, 186, 252))
$name      = [Img]::ColorToAlpha($src, (New-Object Drawing.Rectangle 89, 307, 368, 71))
$full      = [Img]::ColorToAlpha($src, (New-Object Drawing.Rectangle 78, 16, 392, 406))
[Img]::Save($markPad, (Join-Path $assets 'logo_mark.png'))
[Img]::Save($name, (Join-Path $assets 'logo_name.png'))
[Img]::Save($full, (Join-Path $assets 'logo_full.png'))

# Web app (iPhone home screen / PWA) icons
[Img]::Square($markTight, 180, 0.62, (Join-Path $assets 'apple-touch-icon.png'))
[Img]::Square($markTight, 192, 0.62, (Join-Path $assets 'icon-192.png'))
[Img]::Square($markTight, 512, 0.62, (Join-Path $assets 'icon-512.png'))
[Img]::Square($markTight, 512, 0.46, (Join-Path $assets 'icon-maskable-512.png'))

$dens = @{ 'mdpi' = 1.0; 'hdpi' = 1.5; 'xhdpi' = 2.0; 'xxhdpi' = 3.0; 'xxxhdpi' = 4.0 }
foreach ($d in $dens.Keys) {
  $dir = Join-Path $res "mipmap-$d"
  New-Item -ItemType Directory -Force $dir | Out-Null
  [Img]::Legacy($markTight, [int](48 * $dens[$d]), (Join-Path $dir 'ic_launcher.png'))
  [Img]::Foreground($markTight, [int](108 * $dens[$d]), (Join-Path $dir 'ic_launcher_foreground.png'))
}
$src.Dispose()
Get-ChildItem $assets, (Join-Path $res 'mipmap-*') -Recurse -File | ForEach-Object { '{0}  {1} bytes' -f $_.FullName.Substring($root.Length + 1), $_.Length }
