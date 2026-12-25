import os
import subprocess
import threading
import time
from tkinter import *
from tkinter import filedialog
from tkinter.ttk import Combobox, Progressbar

# ---------------- CONFIG ----------------

QUALITY_PRESETS = {
    "Low": 30,
    "Medium": 26,
    "High": 23,
    "Telegram": 28,
    "Manual": None
}

RES_PRESETS = ["Original", "1920x1080", "1280x720", "854x480"]

# ---------------- STATE ----------------

process = None
paused = False
cancelled = False
total_duration = 0

# ---------------- HELPERS ----------------

def get_duration(path):
    cmd = [
        "ffprobe", "-v", "error",
        "-show_entries", "format=duration",
        "-of", "default=noprint_wrappers=1:nokey=1",
        path
    ]
    r = subprocess.run(cmd, capture_output=True, text=True)
    try:
        return float(r.stdout.strip())
    except ValueError:
        return 0.0

def update_size_info():
    if not video_path.get():
        return
    if not crf_var.get().isdigit():
        return

    original_size = get_file_size_mb(video_path.get())
    estimated_size = estimate_output_size_mb(
        total_duration,
        crf_var.get(),
        res_var.get()
    )

    size_info_var.set(
        f"Original: {original_size:.1f} MB | "
        f"Estimated: {estimated_size:.1f} MB"
    )

def get_file_size_mb(path):
    return os.path.getsize(path) / (1024 * 1024)

def estimate_output_size_mb(duration_sec, crf, resolution):
    crf = int(crf)

    if crf <= 23:
        video_mbps = 4.5
    elif crf <= 26:
        video_mbps = 2.5
    elif crf <= 28:
        video_mbps = 1.8
    else:
        video_mbps = 1.2

    # تأثير رزولوشن
    if resolution == "1280x720":
        video_mbps *= 0.65
    elif resolution == "854x480":
        video_mbps *= 0.45

    audio_mbps = 0.128
    total_mbps = video_mbps + audio_mbps

    size_mb = (total_mbps * duration_sec) / 8
    return size_mb

# ---------------- UI LOGIC ----------------

def browse_video():
    global total_duration
    path = filedialog.askopenfilename(
        title="Select Video",
        filetypes=[("Video Files", "*.*")]
    )
    if not path:
        return

    video_path.set(path)
    dur = get_duration(path)
    total_duration = dur

    info_var.set(f"Duration: {dur:.1f} sec")

    crf_entry.config(state="normal")
    res_box.config(state="readonly")
    update_size_info()

def on_quality_change(event=None):
    q = quality_var.get()
    if q != "Manual":
        crf_var.set(str(QUALITY_PRESETS[q]))
    update_size_info()

def manual_override(*args):
    quality_var.set("Manual")
    update_size_info()

# ---------------- CONTROL ----------------

def toggle_pause():
    global paused
    if not process:
        return
    paused = not paused
    pause_btn.config(text="▶ Resume" if paused else "⏸ Pause")

def cancel_all():
    global cancelled
    cancelled = True
    if process:
        process.kill()
    status_var.set("❌ Cancelled")

# ---------------- COMPRESS ----------------

def start_compress():
    threading.Thread(target=compress, daemon=True).start()

def compress():
    global process, paused, cancelled
    cancelled = False
    paused = False
    progress["value"] = 0

    inp = video_path.get()
    if not inp:
        status_var.set("❌ No video selected")
        return

    crf = crf_var.get()
    if not crf.isdigit():
        status_var.set("❌ Invalid CRF")
        return

    if total_duration == 0:
        status_var.set("❌ Cannot determine video duration")
        return

    scale = []
    if res_var.get() != "Original":
        w, h = res_var.get().split("x")
        scale = ["-vf", f"scale={w}:{h}"]

    out = os.path.splitext(inp)[0] + "_compressed.mp4"

    cmd = [
        "ffmpeg", "-y",
        "-i", inp,
        "-vcodec", "libx264",
        "-preset", "veryfast",
        "-crf", crf,
        *scale,
        "-acodec", "aac",
        "-b:a", "128k",
        out
    ]

    process = subprocess.Popen(
        cmd,
        stderr=subprocess.PIPE,
        text=True
    )

    for line in process.stderr:
        if cancelled:
            return

        while paused:
            time.sleep(0.2)

        if "time=" in line:
            try:
                # استخراج رشتهٔ زمان
                time_str = line.split("time=")[1].split(" ")[0].strip()
                # تجزیهٔ زمان با فرمت‌های مختلف
                parts = time_str.split(':')
                if len(parts) == 3:
                    h, m, s = parts
                    sec = int(h) * 3600 + int(m) * 60 + float(s)
                elif len(parts) == 2:
                    m, s = parts
                    sec = int(m) * 60 + float(s)
                elif len(parts) == 1:
                    sec = float(parts[0])  # فقط ثانیه
                else:
                    continue

                percent = (sec / total_duration) * 100
                progress["value"] = percent
                status_var.set(f"{percent:.1f}%")
            except (ValueError, IndexError, ZeroDivisionError):
                # در صورت بروز خطا، این خط را نادیده بگیر
                continue

    process.wait()
    if not cancelled:
        progress["value"] = 100
        status_var.set("✅ Done")

# ---------------- THEME ----------------

def apply_theme():
    dark = theme_var.get() == "Dark"
    bg = "#1e1e1e" if dark else "#f0f0f0"
    fg = "white" if dark else "black"

    root.configure(bg=bg)
    for w in root.winfo_children():
        try:
            w.configure(bg=bg, fg=fg)
        except:
            pass

# ---------------- UI ----------------

root = Tk()
root.title("Video Compressor")
root.geometry("520x480")
root.resizable(False, False)

video_path = StringVar()
info_var = StringVar()
size_info_var = StringVar()
Label(root, textvariable=size_info_var).pack(pady=5)
quality_var = StringVar(value="Telegram")
crf_var = StringVar()
res_var = StringVar(value="Original")
theme_var = StringVar(value="Dark")
status_var = StringVar()

Button(root, text="Browse Video", command=browse_video).pack(pady=8)
Entry(root, textvariable=video_path, width=65).pack()

Label(root, text="Quality").pack()
qbox = Combobox(root, textvariable=quality_var, values=list(QUALITY_PRESETS.keys()), state="readonly")
qbox.pack()
qbox.bind("<<ComboboxSelected>>", on_quality_change)

Label(root, textvariable=info_var).pack(pady=5)

Label(root, text="CRF").pack()
crf_entry = Entry(root, textvariable=crf_var, state="disabled")
crf_entry.pack()
crf_var.trace_add("write", manual_override)

Label(root, text="Resolution").pack()
res_box = Combobox(root, textvariable=res_var, values=RES_PRESETS, state="disabled")
res_box.pack()
res_var.trace_add("write", manual_override)

Label(root, text="Theme").pack()
Combobox(root, textvariable=theme_var, values=["Dark", "Light"], state="readonly").pack()
Button(root, text="Apply Theme", command=apply_theme).pack(pady=5)

Button(root, text="▶ Start", command=start_compress).pack(pady=8)
pause_btn = Button(root, text="⏸ Pause", command=toggle_pause)
pause_btn.pack()
Button(root, text="❌ Cancel", command=cancel_all).pack()

progress = Progressbar(root, length=420, maximum=100)
progress.pack(pady=10)

Label(root, textvariable=status_var).pack()

apply_theme()
root.mainloop()