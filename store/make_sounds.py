"""Мягкие звуки уведомлений для каждого типа привычки.

Запуск: python store/make_sounds.py app/src/main/res/raw
Синтез колокольчиков (синус + обертоны с затуханием), только стандартная библиотека.
"""
import math
import struct
import sys
import wave
from pathlib import Path

RATE = 22050


def bell(freq, start, length=1.2, volume=0.5, decay=4.0):
    """Нота колокольчика: (start, samples)."""
    n = int(length * RATE)
    out = []
    for i in range(n):
        t = i / RATE
        env = min(1.0, t / 0.008) * math.exp(-decay * t)  # мягкая атака, плавное затухание
        v = (math.sin(2 * math.pi * freq * t)
             + 0.35 * math.sin(2 * math.pi * freq * 2 * t) * math.exp(-2 * t)
             + 0.12 * math.sin(2 * math.pi * freq * 3.01 * t) * math.exp(-4 * t))
        out.append(v * env * volume)
    return int(start * RATE), out


def render(notes, path):
    total = max(s + len(x) for s, x in notes)
    mix = [0.0] * total
    for s, x in notes:
        for i, v in enumerate(x):
            mix[s + i] += v
    peak = max(abs(v) for v in mix) or 1.0
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(b"".join(struct.pack("<h", int(v / peak * 0.8 * 32767)) for v in mix))


# частоты нот
C5, E5, G5, A5, C6, D5, F5, G4, A4, C4, E4, G3 = 523.25, 659.25, 783.99, 880.0, 1046.5, 587.33, 698.46, 392.0, 440.0, 261.63, 329.63, 196.0

SOUNDS = {
    # спорт — бодрое восходящее арпеджио
    "sound_sport": [bell(C5, 0, 0.8), bell(E5, 0.09, 0.8), bell(G5, 0.18, 0.8), bell(C6, 0.27, 1.2)],
    # перед сном — тихие низкие ноты вниз
    "sound_night": [bell(G4, 0, 1.6, decay=2.2), bell(E4, 0.35, 1.6, decay=2.2), bell(C4, 0.7, 2.0, decay=1.8)],
    # родные — тёплые два звука
    "sound_family": [bell(G4, 0, 1.2, decay=3), bell(C5, 0.22, 1.6, decay=2.5), bell(E5, 0.22, 1.6, 0.25, decay=2.5)],
    # чтение — один светлый колокольчик
    "sound_reading": [bell(A5, 0, 1.6, decay=2.5), bell(E5, 0, 1.6, 0.3, decay=2.5)],
    # развитие — короткие «цифровые» капли
    "sound_it": [bell(E5, 0, 0.3, decay=12), bell(A5, 0.1, 0.3, decay=12), bell(E5, 0.2, 0.3, decay=12), bell(C6, 0.3, 0.9, decay=5)],
    # мышление — длинная «поющая чаша»
    "sound_mind": [bell(G3, 0, 2.5, 0.6, decay=1.2), bell(G3 * 2.01, 0, 2.5, 0.2, decay=1.5)],
    # остальное — простой двузвучный сигнал
    "sound_chime": [bell(E5, 0, 0.9), bell(C5, 0.16, 1.2)],
}

if __name__ == "__main__":
    out = Path(sys.argv[1])
    out.mkdir(parents=True, exist_ok=True)
    for name, notes in SOUNDS.items():
        render(notes, out / f"{name}.wav")
        print(name)
