package com.example.audio

object WebAudioReference {
    const val WEB_AUDIO_JS_CODE = """// Low-latency Web Audio API Doppler Node Chain (Note 8 optimized)
const C_SOUND = 343.0;
const INV_C = 1.0 / C_SOUND;
const LOG2_E = Math.LOG2E;

class DopplerWebAudioNodeChain {
  constructor(baseFreqHz = 360) {
    this.ctx = new (window.AudioContext || window.webkitAudioContext)({
      latencyHint: 'interactive',
      sampleRate: 22050, // Light CPU load on Note 8
    });
    this.osc = this.ctx.createOscillator();
    this.osc.type = 'sawtooth';
    this.osc.frequency.value = baseFreqHz;

    this.filter = this.ctx.createBiquadFilter();
    this.filter.type = 'lowpass';
    this.filter.frequency.value = 3200;

    this.gainNode = this.ctx.createGain();
    this.gainNode.gain.value = 0.0;

    this.osc.connect(this.filter);
    this.filter.connect(this.gainNode);
    this.gainNode.connect(this.ctx.destination);
    this.osc.start();
  }

  update(srcX, srcY, velX, velY, obsX, obsY) {
    const dx = obsX - srcX;
    const dy = obsY - srcY;
    const distSq = dx * dx + dy * dy + 1e-4;
    const invDist = 1.0 / Math.sqrt(distSq);
    const vr = (dx * velX + dy * velY) * invDist;

    // Doppler pitch ratio & cents detune: 1200 * log2(c / (c - vr))
    const denom = Math.max(C_SOUND - vr, C_SOUND * 0.14);
    const ratio = Math.min(Math.max(C_SOUND * (1.0 / denom), 0.35), 3.2);
    const detuneCents = 1200.0 * Math.log(ratio) * LOG2_E;

    // Fast inverse-distance gain with soft knee
    const gain = Math.min(1.0, 12.0 * invDist * 0.75);
    const airCutoff = Math.max(900, 8200 - (1.0 / invDist) * 28.0);

    const t = this.ctx.currentTime;
    const tau = 0.015; // 15ms glitch-free exponential ramp
    this.osc.detune.setTargetAtTime(detuneCents, t, tau);
    this.gainNode.gain.setTargetAtTime(gain, t, tau);
    this.filter.frequency.setTargetAtTime(airCutoff, t, 0.025);
  }
}"""
}
