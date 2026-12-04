import { SoundTouchNode } from '@soundtouchjs/audio-worklet'
import processorUrl from '@soundtouchjs/audio-worklet/processor?url'

export interface AudioTrackSource {
  id: string
  url: string
}

export const MIN_LOOP_DURATION = 1

interface LoopRange {
  start: number
  end: number
}

const WAVEFORM_POINTS = 1000
const LOOP_CROSSFADE = 0.01
const LOOP_SCHEDULE_AHEAD = 1.5
const LOOP_SCHEDULE_INTERVAL = 250

class AudioTrack {
  readonly id: string

  private readonly context: AudioContext
  private readonly gain: GainNode
  private buffer: AudioBuffer | null = null
  private peaks: Float32Array = new Float32Array()
  private readonly sources = new Map<AudioBufferSourceNode, GainNode | null>()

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
    this.peaks = this.calculatePeaks(this.buffer)
  }

  start(when: number, offset: number, rate: number): void {
    if (!this.buffer) return

    const source = this.context.createBufferSource()
    source.buffer = this.buffer
    source.playbackRate.value = rate
    source.connect(this.gain)
    this.sources.set(source, null)
    source.onended = () => this.removeSource(source)
    source.start(when, offset)
  }

  startLoopSegment(
    when: number,
    offset: number,
    duration: number,
    fadeIn: number,
    fadeOut: number,
    rate: number,
  ): void {
    if (!this.buffer) return

    const source = this.context.createBufferSource()
    const segmentGain = this.context.createGain()
    const endTime = when + duration / rate
    const fadeInDuration = Math.min(fadeIn, duration / 2) / rate
    const fadeOutDuration = Math.min(fadeOut, duration / 2) / rate

    source.buffer = this.buffer
    source.playbackRate.value = rate
    source.connect(segmentGain)
    segmentGain.connect(this.gain)

    segmentGain.gain.setValueAtTime(fadeInDuration > 0 ? 0 : 1, when)
    if (fadeInDuration > 0) {
      segmentGain.gain.linearRampToValueAtTime(1, when + fadeInDuration)
    }
    if (fadeOutDuration > 0) {
      segmentGain.gain.setValueAtTime(1, endTime - fadeOutDuration)
      segmentGain.gain.linearRampToValueAtTime(0, endTime)
    }

    this.sources.set(source, segmentGain)
    source.onended = () => this.removeSource(source)
    source.start(when, offset, duration)
  }

  stop(): void {
    this.sources.forEach((segmentGain, source) => {
      source.onended = null
      source.stop()
      source.disconnect()
      segmentGain?.disconnect()
    })
    this.sources.clear()
  }

  setGain(value: number): void {
    this.gain.gain.setValueAtTime(value, this.context.currentTime)
  }

  setPlaybackRate(rate: number, when: number): void {
    this.sources.forEach((_, source) => source.playbackRate.setValueAtTime(rate, when))
  }

  get duration(): number {
    return this.buffer?.duration ?? 0
  }

  get waveformPeaks(): Float32Array {
    return this.peaks
  }

  destroy(): void {
    this.stop()
    this.gain.disconnect()
  }

  private calculatePeaks(buffer: AudioBuffer): Float32Array {
    const peakCount = Math.min(WAVEFORM_POINTS, buffer.length)
    const peaks = new Float32Array(peakCount)
    let largestPeak = 0

    for (let peakIndex = 0; peakIndex < peakCount; peakIndex += 1) {
      const start = Math.floor((peakIndex * buffer.length) / peakCount)
      const end = Math.floor(((peakIndex + 1) * buffer.length) / peakCount)
      let peak = 0

      for (let channel = 0; channel < buffer.numberOfChannels; channel += 1) {
        const samples = buffer.getChannelData(channel)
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

    return peaks
  }

  private removeSource(source: AudioBufferSourceNode): void {
    const segmentGain = this.sources.get(source)
    source.disconnect()
    segmentGain?.disconnect()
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
  private startedAt = 0
  private pausedAt = 0
  private loop: LoopRange | null = null
  private nextLoopTime = 0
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

    await this.context.resume()

    const when = this.context.currentTime + 0.02
    this.startedAt = when
    if (this.loop) {
      this.startLoop(when)
    } else {
      this.tracks.forEach((track) => track.start(when, this.pausedAt, this.rate))
    }
    this.playing = true
  }

  pause(): void {
    if (!this.playing) return

    this.pausedAt = this.getPosition()
    this.stopSources()
    this.playing = false
  }

  async seek(position: number): Promise<void> {
    const nextPosition = this.loop
      ? this.normalizeLoopPosition(position)
      : Math.min(Math.max(position, 0), this.duration)
    const wasPlaying = this.playing

    this.stopSources()
    this.playing = false
    this.pausedAt = nextPosition

    if (wasPlaying && nextPosition < this.duration) await this.play()
  }

  getPosition(): number {
    if (!this.playing) return this.pausedAt

    const elapsed = Math.max(0, this.context.currentTime - this.startedAt) * this.rate
    if (this.loop) {
      const firstCycle = this.loop.end - this.pausedAt - LOOP_CROSSFADE

      if (elapsed < firstCycle) return this.pausedAt + elapsed

      const cycleDuration = this.loop.end - this.loop.start - LOOP_CROSSFADE
      return this.loop.start + ((elapsed - firstCycle) % cycleDuration)
    }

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
    if (!Number.isFinite(rate) || rate <= 0 || rate === this.rate) return

    const position = this.getPosition()
    const when = this.context.currentTime
    this.rate = rate
    this.soundTouch?.playbackRate.setValueAtTime(rate, when)
    if (!this.playing) return

    this.pausedAt = position
    this.startedAt = Math.max(this.startedAt, when)
    if (this.loop) {
      this.stopSources()
      this.startLoop(this.startedAt)
    } else {
      this.tracks.forEach((track) => track.setPlaybackRate(rate, when))
    }
  }

  async setLoop(start: number, end: number): Promise<void> {
    if (start < 0 || end > this.duration || end - start < MIN_LOOP_DURATION) {
      throw new Error('Некорректные точки A/B')
    }

    const wasPlaying = this.playing
    const currentPosition = this.getPosition()

    this.stopSources()
    this.playing = false
    this.loop = { start, end }
    this.pausedAt =
      currentPosition >= start && currentPosition < end - LOOP_CROSSFADE
        ? currentPosition
        : start

    if (wasPlaying) await this.play()
  }

  async clearLoop(): Promise<void> {
    if (!this.loop) return

    const wasPlaying = this.playing
    const currentPosition = this.getPosition()

    this.stopSources()
    this.playing = false
    this.loop = null
    this.pausedAt = currentPosition

    if (wasPlaying) await this.play()
  }

  getPeaks(id: string): Float32Array {
    const track = this.getTrack(id)
    const visiblePeaks = Math.ceil(
      (this.duration / track.duration) * track.waveformPeaks.length,
    )
    return track.waveformPeaks.subarray(0, visiblePeaks)
  }

  setMasterVolume(volume: number): void {
    const nextVolume = this.clampVolume(volume)
    this.masterGain.gain.setValueAtTime(nextVolume, this.context.currentTime)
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
    if (this.loopTimer !== null) {
      window.clearInterval(this.loopTimer)
      this.loopTimer = null
    }
    this.tracks.forEach((track) => track.stop())
  }

  private startLoop(when: number): void {
    if (!this.loop) return

    this.pausedAt = this.normalizeLoopPosition(this.pausedAt)
    const firstDuration = this.loop.end - this.pausedAt

    this.tracks.forEach((track) =>
      track.startLoopSegment(
        when,
        this.pausedAt,
        firstDuration,
        0,
        LOOP_CROSSFADE,
        this.rate,
      ),
    )

    this.nextLoopTime = when + (firstDuration - LOOP_CROSSFADE) / this.rate
    this.scheduleLoopSegments()
    this.loopTimer = window.setInterval(
      () => this.scheduleLoopSegments(),
      LOOP_SCHEDULE_INTERVAL,
    )
  }

  private scheduleLoopSegments(): void {
    if (!this.loop) return

    const duration = this.loop.end - this.loop.start
    const cycleDuration = (duration - LOOP_CROSSFADE) / this.rate
    const scheduleUntil = this.context.currentTime + LOOP_SCHEDULE_AHEAD

    while (this.nextLoopTime < scheduleUntil) {
      const when = this.nextLoopTime
      this.tracks.forEach((track) =>
        track.startLoopSegment(
          when,
          this.loop!.start,
          duration,
          LOOP_CROSSFADE,
          LOOP_CROSSFADE,
          this.rate,
        ),
      )
      this.nextLoopTime += cycleDuration
    }
  }

  private normalizeLoopPosition(position: number): number {
    if (!this.loop) return position
    if (position < this.loop.start || position >= this.loop.end - LOOP_CROSSFADE) {
      return this.loop.start
    }
    return position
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
