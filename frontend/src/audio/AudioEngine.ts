import { SoundTouchNode } from '@soundtouchjs/audio-worklet'
import processorUrl from './workspace-audio-processor.js?worker&url'
import type { SpeedRampConfig } from '../types'

export interface AudioTrackSource {
  id: string
  url: string
}

export const MIN_LOOP_DURATION = 1

export interface WaveformPeaks {
  values: Float32Array
  secondsPerPeak: number
}

interface LoopRange {
  start: number
  end: number
}

interface LoopPass {
  when: number
  offset: number
  rateAt: number
  entryRate: number
  rate: number
  nextAt: number
  repetitions: number
  full: boolean
}

const SAMPLES_PER_PEAK = 64
const LOOP_CROSSFADE = 0.01
const LOOP_SCHEDULE_AHEAD = 1.5
const LOOP_SCHEDULE_INTERVAL = 250
const VOLUME_SMOOTHING = 0.005
const PLAYBACK_START_LEAD = 0.008

class AudioTrack {
  readonly id: string

  private readonly context: AudioContext
  private readonly gain: GainNode
  private buffer: AudioBuffer | null = null
  waveformPeaks: WaveformPeaks = { values: new Float32Array(), secondsPerPeak: 1 }
  private readonly sources = new Map<AudioBufferSourceNode, { when: number; gain?: GainNode }>()

  volume = 1
  muted = false
  solo = false

  constructor(id: string, context: AudioContext, destination: AudioNode) {
    this.id = id
    this.context = context
    this.gain = context.createGain()
    this.gain.connect(destination)
  }

  async load(url: string): Promise<void> {
    const response = await fetch(url)
    if (!response.ok) {
      throw new Error(`Не удалось загрузить дорожку ${this.id}`)
    }

    const encodedAudio = await response.arrayBuffer()
    this.buffer = await this.context.decodeAudioData(encodedAudio)
    this.waveformPeaks = this.calculatePeaks(this.buffer)
  }

  start(when: number, offset: number, rate: number): void {
    if (!this.buffer) return

    const source = this.context.createBufferSource()
    source.buffer = this.buffer
    source.playbackRate.value = rate
    source.connect(this.gain)
    this.sources.set(source, { when })
    source.onended = () => this.removeSource(source)
    source.start(when, offset)
  }

  startLoopSegment(pass: LoopPass, duration: number, endTime: number): void {
    if (!this.buffer) return

    const source = this.context.createBufferSource()
    const segmentGain = this.context.createGain()
    const { when, offset, rateAt, entryRate, rate, nextAt } = pass

    source.buffer = this.buffer
    source.playbackRate.value = entryRate
    if (rate !== entryRate) source.playbackRate.setValueAtTime(rate, rateAt)
    source.connect(segmentGain)
    segmentGain.connect(this.gain)

    if (rateAt > when) {
      segmentGain.gain.setValueAtTime(0, when)
      segmentGain.gain.linearRampToValueAtTime(1, rateAt)
    }
    segmentGain.gain.setValueAtTime(1, nextAt)
    segmentGain.gain.linearRampToValueAtTime(0, endTime)

    this.sources.set(source, { when, gain: segmentGain })
    source.onended = () => this.removeSource(source)
    source.start(when, offset, duration)
  }

  stop(from = -Infinity): void {
    this.sources.forEach(({ when }, source) => {
      if (when < from) return
      source.onended = null
      source.stop()
      this.removeSource(source)
    })
  }

  setGain(value: number): void {
    this.gain.gain.setTargetAtTime(value, this.context.currentTime, VOLUME_SMOOTHING)
  }

  setPlaybackRate(rate: number, when: number): void {
    this.sources.forEach((_, source) => source.playbackRate.setValueAtTime(rate, when))
  }

  get duration(): number {
    return this.buffer?.duration ?? 0
  }

  destroy(): void {
    this.stop()
    this.gain.disconnect()
  }

  private calculatePeaks(buffer: AudioBuffer): WaveformPeaks {
    const channels = Array.from({ length: buffer.numberOfChannels }, (_, channel) => buffer.getChannelData(channel))
    const peaks = new Float32Array(Math.ceil(buffer.length / SAMPLES_PER_PEAK))
    let largestPeak = 0

    for (let peakIndex = 0; peakIndex < peaks.length; peakIndex += 1) {
      const start = peakIndex * SAMPLES_PER_PEAK
      const end = Math.min(start + SAMPLES_PER_PEAK, buffer.length)
      let peak = 0

      for (const samples of channels) {
        for (let sample = start; sample < end; sample += 1) {
          peak = Math.max(peak, Math.abs(samples[sample]))
        }
      }

      peaks[peakIndex] = peak
      largestPeak = Math.max(largestPeak, peak)
    }

    if (largestPeak > 0) {
      for (let index = 0; index < peaks.length; index += 1) {
        peaks[index] /= largestPeak
      }
    }

    return { values: peaks, secondsPerPeak: SAMPLES_PER_PEAK / buffer.sampleRate }
  }

  private removeSource(source: AudioBufferSourceNode): void {
    source.disconnect()
    this.sources.get(source)?.gain?.disconnect()
    this.sources.delete(source)
  }
}

export class AudioEngine {
  private readonly context: AudioContext
  private readonly masterGain: GainNode
  private readonly tracks = new Map<string, AudioTrack>()

  private soundTouch: SoundTouchNode | null = null
  private rate = 1
  private playing = false
  private playRequest = 0
  private seekRevision = 0
  private startedAt = 0
  private pausedAt = 0
  private loop: LoopRange | null = null
  private speedRamp: SpeedRampConfig | null = null
  private repetitions = 0
  private resumeFullPass = false
  private readonly loopPasses: LoopPass[] = []
  private loopTimer: number | null = null

  constructor() {
    this.context = new AudioContext()
    this.masterGain = this.context.createGain()
    this.masterGain.connect(this.context.destination)
  }

  async loadTracks(sources: AudioTrackSource[]): Promise<void> {
    this.stopSources()
    this.playing = false
    this.tracks.forEach((track) => track.destroy())
    this.tracks.clear()
    this.pausedAt = 0
    this.loop = null
    this.repetitions = 0
    this.resumeFullPass = false

    if (!this.soundTouch) {
      await SoundTouchNode.register(this.context, processorUrl)
      if (this.context.state === 'closed') return
      this.soundTouch = new SoundTouchNode({ context: this.context })
      this.soundTouch.playbackRate.value = this.rate
      this.soundTouch.connect(this.masterGain)
    }

    const destination = this.soundTouch
    const loading = sources.map(async ({ id, url }) => {
      const track = new AudioTrack(id, this.context, destination)
      this.tracks.set(id, track)
      await track.load(url)
    })

    await Promise.all(loading)
    this.applyTrackGains()
  }

  async play(): Promise<void> {
    if (this.playing || this.duration === 0) return
    if (this.pausedAt >= this.duration) this.pausedAt = 0

    const request = ++this.playRequest
    if (this.context.state !== 'running') await this.context.resume()
    if (request !== this.playRequest || this.context.state === 'closed') return

    this.startPlayback(this.context.currentTime + PLAYBACK_START_LEAD)
  }

  private startPlayback(when: number): void {
    this.startedAt = when
    if (this.loop) {
      this.rate = Math.min(this.rate, this.rampLimit)
      this.soundTouch?.playbackRate.setValueAtTime(this.rate, when)
      this.startLoop(when)
    } else {
      this.tracks.forEach((track) => track.start(when, this.pausedAt, this.rate))
    }
    this.playing = true
  }

  pause(): void {
    this.playRequest += 1
    if (!this.playing) return

    this.pausedAt = this.getPosition()
    this.resumeFullPass = this.loopPasses[0]?.full ?? false
    this.stopSources()
    this.playing = false
  }

  async seek(position: number, { resumePlayback = false, exitLoop = false, clampToLoop = false } = {}): Promise<void> {
    if (!Number.isFinite(position)) return
    this.getPosition()
    if (exitLoop) this.loop = null
    const loop = this.loop
    const nextPosition = loop && !clampToLoop
      ? this.normalizeLoopPosition(position)
      : Math.min(Math.max(position, loop?.start ?? 0), loop?.end ?? this.duration)
    const keepPlaying = (this.playing || resumePlayback) && (loop !== null || nextPosition < this.duration)

    await this.restartFrom(nextPosition, keepPlaying)
  }

  setScrubbing(enabled: boolean): void {
    this.soundTouch?.parameters.get('scrubbing')?.setValueAtTime(Number(enabled), this.context.currentTime)
  }

  getPosition(): number {
    if (!this.playing) return this.pausedAt

    const now = this.context.currentTime
    const pass = this.currentLoopPass()
    if (pass && this.loop) {
      const overlap = Math.max(0, Math.min(now, pass.rateAt) - pass.when)
      const elapsed = Math.max(0, now - pass.rateAt)
      return Math.min(this.loop.end, pass.offset + overlap * pass.entryRate + elapsed * pass.rate)
    }

    const elapsed = Math.max(0, now - this.startedAt) * this.rate
    const position = this.pausedAt + elapsed
    if (position >= this.duration) {
      this.pausedAt = this.duration
      this.playing = false
      this.stopSources()
      return this.duration
    }

    return position
  }

  setTempo(rate: number): void {
    if (!Number.isFinite(rate) || rate <= 0) return

    const position = this.getPosition()
    if (this.loop) rate = Math.min(rate, this.rampLimit)
    if (rate === this.rate) return
    const when = this.context.currentTime
    this.rate = rate

    if (this.playing && this.loop) {
      this.pausedAt = position
      this.resumeFullPass = this.loopPasses[0]?.full ?? false
      this.stopSources()
      this.startLoop(Math.max(this.startedAt, when))
      return
    }

    this.soundTouch?.playbackRate.setValueAtTime(rate, when)
    if (this.playing) {
      this.pausedAt = position
      this.startedAt = Math.max(this.startedAt, when)
      this.tracks.forEach((track) => track.setPlaybackRate(rate, when))
    }
  }

  get tempo(): number {
    this.currentLoopPass()
    return this.rate
  }

  get isPlaying(): boolean {
    return this.playing
  }

  setSpeedRamp(config: SpeedRampConfig | null): void {
    const current = this.currentLoopPass()
    this.speedRamp = config
    this.repetitions = 0
    if (!current) return

    current.repetitions = 0
    const next = this.loopPasses[1]
    if (next) {
      this.tracks.forEach((track) => track.stop(next.when))
      this.soundTouch?.playbackRate.cancelScheduledValues(next.when)
      this.loopPasses.length = 1
    }
    this.scheduleLoopSegments()
  }

  async setLoop(start: number, end: number): Promise<void> {
    if (start < 0 || end > this.duration || end - start < MIN_LOOP_DURATION) {
      throw new Error('Некорректные точки A/B')
    }

    const currentPosition = this.getPosition()
    const wasPlaying = this.playing
    this.loop = { start, end }
    const nextPosition =
      currentPosition >= start && currentPosition < end - LOOP_CROSSFADE
        ? currentPosition
        : start

    await this.restartFrom(nextPosition, wasPlaying)
  }

  async clearLoop(): Promise<void> {
    if (!this.loop) return

    const currentPosition = this.getPosition()
    const wasPlaying = this.playing
    this.loop = null
    await this.restartFrom(currentPosition, wasPlaying)
  }

  private async restartFrom(position: number, keepPlaying: boolean): Promise<void> {
    // Drop the previous sources and worklet history before scheduling the new offset.
    this.stopSources()
    this.playing = false
    this.repetitions = 0
    this.resumeFullPass = false
    this.pausedAt = position

    if (keepPlaying) await this.play()
  }

  getPeaks(id: string): WaveformPeaks {
    return this.getTrack(id).waveformPeaks
  }

  setMasterVolume(volume: number): void {
    const nextVolume = this.clampVolume(volume)
    this.masterGain.gain.setTargetAtTime(nextVolume, this.context.currentTime, VOLUME_SMOOTHING)
  }

  setTrackVolume(id: string, volume: number): void {
    this.getTrack(id).volume = this.clampVolume(volume)
    this.applyTrackGains()
  }

  setMuted(id: string, muted: boolean): void {
    this.getTrack(id).muted = muted
    this.applyTrackGains()
  }

  setSolo(id: string, solo: boolean): void {
    this.getTrack(id).solo = solo
    this.applyTrackGains()
  }

  get duration(): number {
    const durations = [...this.tracks.values()]
      .map((track) => track.duration)
      .filter((duration) => duration > 0)

    return durations.length === 0 ? 0 : Math.min(...durations)
  }

  async destroy(): Promise<void> {
    this.stopSources()
    this.playing = false
    this.tracks.forEach((track) => track.destroy())
    this.tracks.clear()
    this.soundTouch?.disconnect()
    this.soundTouch?.port.close()
    this.masterGain.disconnect()
    await this.context.close()
  }

  private stopSources(): void {
    this.playRequest += 1
    if (this.loopTimer !== null) {
      window.clearInterval(this.loopTimer)
      this.loopTimer = null
    }
    this.tracks.forEach((track) => track.stop())
    this.loopPasses.length = 0
    const now = this.context.currentTime
    this.soundTouch?.parameters.get('seekRevision')?.setValueAtTime(++this.seekRevision, now)
    this.soundTouch?.playbackRate.cancelScheduledValues(now)
    this.soundTouch?.playbackRate.setValueAtTime(this.rate, now)
  }

  private startLoop(when: number): void {
    if (!this.loop) return

    this.pausedAt = this.normalizeLoopPosition(this.pausedAt)
    this.schedulePass({
      when,
      offset: this.pausedAt,
      rateAt: when,
      entryRate: this.rate,
      rate: this.rate,
      repetitions: this.repetitions,
      full: this.resumeFullPass || this.pausedAt === this.loop.start,
    }, this.loop.end)

    this.scheduleLoopSegments()
    this.loopTimer = window.setInterval(
      () => this.scheduleLoopSegments(),
      LOOP_SCHEDULE_INTERVAL,
    )
  }

  private scheduleLoopSegments(): void {
    const loop = this.loop
    if (!loop) return

    this.currentLoopPass()
    let previous = this.loopPasses[this.loopPasses.length - 1]
    const scheduleUntil = this.context.currentTime + LOOP_SCHEDULE_AHEAD
    const ramp = this.speedRamp

    while (previous.nextAt < scheduleUntil) {
      const when = previous.nextAt
      const repetitions = previous.repetitions + Number(previous.full)
      const step = ramp && previous.full && repetitions % ramp.repeats_to_speedup === 0
        ? ramp.step_percent / 100
        : 0

      previous = this.schedulePass({
        when,
        offset: loop.start,
        rateAt: when + LOOP_CROSSFADE / previous.rate,
        entryRate: previous.rate,
        rate: Math.min(this.rampLimit, previous.rate + step),
        repetitions,
        full: true,
      }, loop.end)
    }
  }

  private schedulePass(pass: Omit<LoopPass, 'nextAt'>, end: number): LoopPass {
    const duration = end - pass.offset
    const overlap = (pass.rateAt - pass.when) * pass.entryRate
    const endTime = pass.rateAt + (duration - overlap) / pass.rate
    const nextAt = endTime - LOOP_CROSSFADE / pass.rate
    const scheduled = { ...pass, nextAt }

    this.loopPasses.push(scheduled)
    this.tracks.forEach((track) => track.startLoopSegment(scheduled, duration, endTime))
    if (pass.rate !== pass.entryRate) {
      this.soundTouch?.playbackRate.setValueAtTime(pass.rate, pass.rateAt)
    }
    return scheduled
  }

  private currentLoopPass(): LoopPass | undefined {
    const now = this.context.currentTime
    while (this.loopPasses.length > 1 && this.loopPasses[1].when <= now) {
      this.loopPasses.shift()
    }

    const pass = this.loopPasses[0]
    if (pass) {
      this.rate = now < pass.rateAt ? pass.entryRate : pass.rate
      this.repetitions = pass.repetitions
    }
    return pass
  }

  private get rampLimit(): number {
    return this.speedRamp ? this.speedRamp.max_percent / 100 : Infinity
  }

  private normalizeLoopPosition(position: number): number {
    if (!this.loop) return position
    if (position < this.loop.start || position >= this.loop.end) return this.loop.start
    return Math.min(position, this.loop.end - LOOP_CROSSFADE)
  }

  private applyTrackGains(): void {
    const hasSolo = [...this.tracks.values()].some((track) => track.solo)

    this.tracks.forEach((track) => {
      const audible = !track.muted && (!hasSolo || track.solo)
      track.setGain(audible ? track.volume : 0)
    })
  }

  private getTrack(id: string): AudioTrack {
    const track = this.tracks.get(id)
    if (!track) throw new Error(`Дорожка ${id} не найдена`)
    return track
  }

  private clampVolume(volume: number): number {
    return Math.min(Math.max(volume, 0), 1)
  }
}
