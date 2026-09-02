# Format Factory — App Specification

> Android media conversion and processing app powered by FFmpeg Kit.

---

## 1. Project Overview

| Field | Value |
|---|---|
| App Name | Format Factory |
| Package | `com.musadabwe.formatfactory` |
| Platform | Android 8.0+ (API 26+) |
| Language | Kotlin |
| FFmpeg Backend | FFmpeg Kit Full (`com.arthenica:ffmpeg-kit-full:6.0-2`) |
| Architecture | MVVM + Repository pattern |

---

## 2. Feature Domains

### 2.1 Video Conversion
Convert video files between formats using FFmpeg's `-vcodec` and container options.

| Feature | FFmpeg Flag | Notes |
|---|---|---|
| Video format conversion | `-vcodec`, container ext | MP4, MKV, AVI, MOV, FLV, WEBM, TS, M4V |
| Video codec selection | `-vcodec libx264 / libx265 / vp9` | H.264, H.265, VP9 |
| Resolution scaling | `-vf scale=1280:720` | Presets: 4K, 1080p, 720p, 480p, 360p, Custom |
| Frame rate control | `-r 30` | 24, 25, 30, 60, custom fps |
| Bitrate control | `-b:v 1000k` | Manual kbps or CRF mode |
| CRF quality mode | `-crf 23` | 0–51 slider (lower = better) |
| Aspect ratio | `-aspect 16:9` | 16:9, 4:3, 1:1, custom |
| Video rotation | `-vf transpose=1` | 90°, 180°, 270°, flip H/V |
| Deinterlace | `-vf yadif` | For interlaced source video |
| Hardware acceleration | `-hwaccel mediacodec` | MediaCodec on supported devices |
| Two-pass encoding | `-pass 1` / `-pass 2` | Better bitrate accuracy |
| Speed preset | `-preset fast/slow/veryslow` | libx264/x265 only |

---

### 2.2 Audio Conversion
Extract or convert audio using `-acodec` options.

| Feature | FFmpeg Flag | Notes |
|---|---|---|
| Audio format conversion | `-acodec`, container ext | MP3, AAC, OGG, FLAC, WAV, M4A, OPUS, WMA |
| Audio codec selection | `-acodec libmp3lame / aac / libvorbis / flac` | |
| Sample rate | `-ar 44100` | 8000, 22050, 44100, 48000, 96000 Hz |
| Channel layout | `-ac 1` / `-ac 2` | Mono, Stereo, 5.1 |
| Audio bitrate | `-b:a 192k` | 64k–320k |
| Audio quality (VBR) | `-q:a 2` | VBR for MP3 (0–9, lower = better) |
| Volume adjustment | `-af volume=1.5` | Boost or reduce dB |
| Audio normalization | `-af loudnorm` | EBU R128 loudness normalization |
| Pitch shift | `-af asetrate` | Adjust playback pitch |
| Tempo change | `-af atempo=1.5` | Speed up/slow down without pitch |
| Noise reduction | `-af anlmdn` | Adaptive noise filter |
| Audio equalizer | `-af equalizer=f=1000:t=o:w=200:g=5` | Per-band EQ |
| Extract audio from video | `-vn` | Strip video stream |

---

### 2.3 Video Trimming & Cutting
Precise segment extraction.

| Feature | FFmpeg Flag | Notes |
|---|---|---|
| Trim by start + end | `-ss 00:01:00 -to 00:02:00` | Seek then cut |
| Trim by start + duration | `-ss 00:01:00 -t 60` | 60 seconds from start |
| Fast stream copy (no re-encode) | `-c copy` | Near-instant, no quality loss |
| Frame-accurate cut | Drop `-c copy`, force re-encode | Slower but frame-precise |
| Multi-segment cut | concat demuxer | Cut multiple ranges and join |

---

### 2.4 Video Merging & Concatenation
Combine multiple files into one.

| Feature | FFmpeg Flag | Notes |
|---|---|---|
| Concatenate same-format files | `concat demuxer` | Fast, no re-encode |
| Concatenate different formats | `concat filter` | Re-encodes, universal |
| Merge video + audio | `-i video.mp4 -i audio.mp3 -c:v copy -c:a aac` | Replace or mix audio |
| Stack videos side by side | `-filter_complex hstack` | Horizontal stacking |
| Stack videos top/bottom | `-filter_complex vstack` | Vertical stacking |
| Picture-in-picture | `-filter_complex overlay` | Overlay one video on another |

---

### 2.5 Audio Trimming & Merging
Same capabilities as video but audio-only.

| Feature | FFmpeg Flag | Notes |
|---|---|---|
| Trim audio | `-ss -to -c copy` | Stream copy for speed |
| Concatenate audio files | `concat demuxer` | Join MP3s, WAVs, etc. |
| Mix/overlay audio tracks | `-filter_complex amix` | Layer two audio streams |
| Add silence | `-af apad` / `aevalsrc=0` | Pad or insert silence |

---

### 2.6 Thumbnail & Image Extraction
Pull images from video.

| Feature | FFmpeg Flag | Notes |
|---|---|---|
| Extract single frame | `-ss 00:00:05 -frames:v 1` | One JPEG/PNG at timestamp |
| Extract frame sequence | `-vf fps=1` | 1 frame per second |
| Extract all keyframes | `-vf select='eq(pict_type\,I)'` | I-frames only |
| Tile/contact sheet | `-vf thumbnail,tile=5x5` | Grid of thumbnails |

---

### 2.7 GIF Creation
Convert video to animated GIF.

| Feature | FFmpeg Flag | Notes |
|---|---|---|
| Video to GIF | `-vf "fps=10,scale=480:-1" -loop 0` | With palette optimization |
| Palette generation | `palettegen` + `paletteuse` | Two-pass for quality GIFs |
| Loop control | `-loop 0` / `-loop 1` | 0 = infinite |

---

### 2.8 Video Filters & Effects
Visual post-processing.

| Feature | FFmpeg Flag | Notes |
|---|---|---|
| Brightness / Contrast | `-vf eq=brightness=0.1:contrast=1.2` | |
| Saturation | `-vf eq=saturation=1.5` | |
| Grayscale | `-vf hue=s=0` | |
| Sepia tone | `-vf colorchannelmixer` | |
| Blur | `-vf gblur=sigma=5` | Gaussian blur |
| Sharpen | `-vf unsharp` | |
| Vignette | `-vf vignette` | |
| Fade in/out | `-vf "fade=in:0:30,fade=out:270:30"` | Frame-based |
| Speed change | `-vf setpts=0.5*PTS` | 0.5 = 2x speed |
| Slow motion | `-vf setpts=2*PTS` | 2x = half speed |
| Mirror/Flip | `-vf hflip` / `-vf vflip` | |
| Crop | `-vf crop=640:480:100:50` | w:h:x:y |
| Pad / Letterbox | `-vf pad=1920:1080:0:140` | Add black bars |

---

### 2.9 Subtitle Handling

| Feature | FFmpeg Flag | Notes |
|---|---|---|
| Embed subtitles (soft) | `-i sub.srt -c:s mov_text` | Selectable in player |
| Burn subtitles (hard) | `-vf subtitles=sub.srt` | Baked into video |
| Extract subtitles | `-map 0:s:0 output.srt` | Pull SRT/ASS from MKV |
| Remove subtitles | `-sn` | Strip all subtitle streams |

---

### 2.10 Metadata Editing

| Feature | FFmpeg Flag | Notes |
|---|---|---|
| Set title | `-metadata title="My Video"` | |
| Set artist / album | `-metadata artist="Name"` | Audio files |
| Set year / comment | `-metadata year="2024"` | |
| Strip all metadata | `-map_metadata -1` | Privacy / clean output |
| Copy metadata | `-map_metadata 0` | Default behavior |

---

### 2.11 Watermark / Overlay

| Feature | FFmpeg Flag | Notes |
|---|---|---|
| Image watermark | `-filter_complex overlay=W-w-10:H-h-10` | Position: corners, center |
| Text watermark | `-vf drawtext=text='Format Factory':...` | Font, size, color, position |
| Timestamp overlay | `-vf drawtext=text='%{pts\:hms}'` | Burn timecode into frame |

---

### 2.12 Streaming & Advanced Output

| Feature | FFmpeg Flag | Notes |
|---|---|---|
| HLS output | `-f hls -hls_time 10` | Segmented streaming format |
| DASH output | `-f dash` | Adaptive streaming |
| Pipe output | `-f mp4 pipe:1` | For in-memory processing |
| Custom output flags | `-movflags +faststart` | Web-optimized MP4 |

---

### 2.13 Batch Processing
Multiple files processed sequentially or in a queue.

| Feature | Notes |
|---|---|
| Queue manager | Add multiple jobs, process one-by-one |
| Output naming templates | `{filename}_converted`, `{date}_output` |
| Output folder selection | MediaStore or custom path |
| Per-job settings | Each file can have individual FFmpeg params |

---

### 2.14 Presets System
Save and reuse FFmpeg configurations.

| Feature | Notes |
|---|---|
| Built-in presets | "WhatsApp Video", "YouTube 1080p", "Audio CD Quality", "Ringtone", "GIF from Clip" |
| Custom presets | Save current settings as named preset |
| Preset export/import | Share presets as JSON |

---

### 2.15 Progress & Logging

| Feature | Notes |
|---|---|
| Real-time progress bar | Via FFmpegKit statistics callback |
| ETA estimation | Based on duration and elapsed time |
| Session log viewer | Raw FFmpeg output per job |
| Error reporting | Human-readable error messages |
| Cancel job | Mid-job cancellation |

---

## 3. Permissions Required

```xml
<uses-permission android:name="android.permission.READ_MEDIA_VIDEO" />
<uses-permission android:name="android.permission.READ_MEDIA_AUDIO" />
<uses-permission android:name="android.permission.READ_MEDIA_IMAGES" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
```

---

## 4. Architecture

```
UI Layer
  ├── MainActivity (Bottom Nav host)
  ├── ConvertFragment
  ├── TrimFragment
  ├── MergeFragment
  ├── BatchFragment
  ├── PresetsFragment
  └── HistoryFragment

ViewModel Layer
  ├── ConvertViewModel
  ├── TrimViewModel
  ├── MergeViewModel
  └── BatchViewModel

Repository Layer
  └── FFmpegRepository
        ├── buildCommand(): String
        ├── executeAsync()
        └── cancelSession()

Data Layer
  ├── Room DB (presets, history, batch queue)
  └── MediaStore / SAF (file access)
```

---

## 5. Tech Stack

| Layer | Library |
|---|---|
| FFmpeg | `ffmpeg-kit-full:6.0-2` |
| UI | Material Design 3 |
| Navigation | Navigation Component |
| ViewModel | Jetpack ViewModel + LiveData |
| Database | Room |
| File Access | Storage Access Framework (SAF) |
| Background | Foreground Service + Notification |
| Video Preview | ExoPlayer |

---

## 6. Output File Handling

- Default output: app-specific folder in `/Movies/FormatFactory/` via MediaStore
- User can override output folder via SAF directory picker
- Auto-rename to avoid overwriting existing files
- Share sheet on completion

---

## 7. Milestones

| Phase | Features |
|---|---|
| v0.1 | Video conversion, audio extraction, basic trim |
| v0.2 | Merge/concat, audio filters, GIF export |
| v0.3 | Watermark, subtitles, metadata editor |
| v0.4 | Presets system, batch queue, history |
| v1.0 | Polish, performance, error handling, full UI |
