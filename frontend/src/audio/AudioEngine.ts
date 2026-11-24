export interface AudioTrackSource {
  id: string
  url: string
}

const WAVEFORM_POINTS = 1000

class AudioTrack {
  readonly id: string

  private readonly context: AudioContext
  private readonly gain: GainNode
  private buffer: AudioBuffer | null = null
  private peaks: Float32Array = new Float32Array()
  private source: AudioBufferSourceNode | null = null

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

  start(when: number, offset: number): void {
    if (!this.buffer) return

    const source = this.context.createBufferSource()
    source.buffer = this.buffer
    source.connect(this.gain)
    source.start(when, offset)
    this.source = source
  }

  stop(): void {
    if (!this.source) return

    this.source.stop()
    this.source.disconnect()
    this.source = null
  }

  setGain(value: number): void {
    this.gain.gain.setValueAtTime(value, this.context.currentTime)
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
}

export class AudioEngine {
  private readonly context: AudioContext
  private readonly masterGain: GainNode
  private readonly tracks = new Map<string, AudioTrack>()

  private playing = false
  private startedAt = 0
  private pausedAt = 0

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

    const loading = sources.map(async ({ id, url }) => {
      const track = new AudioTrack(id, this.context, this.masterGain)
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
    this.tracks.forEach((track) => track.start(when, this.pausedAt))
    this.startedAt = when - this.pausedAt
    this.playing = true
  }

  pause(): void {
    if (!this.playing) return

    this.pausedAt = this.getPosition()
    this.stopSources()
    this.playing = false
  }

  async seek(position: number): Promise<void> {
    const nextPosition = Math.min(Math.max(position, 0), this.duration)
    const wasPlaying = this.playing

    this.stopSources()
    this.playing = false
    this.pausedAt = nextPosition

    if (wasPlaying && nextPosition < this.duration) await this.play()
  }

  getPosition(): number {
    if (!this.playing) return this.pausedAt

    const position = Math.max(0, this.context.currentTime - this.startedAt)
    if (position >= this.duration) {
      this.pausedAt = this.duration
      this.playing = false
      this.stopSources()
      return this.duration
    }

    return position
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
    this.masterGain.disconnect()
    await this.context.close()
  }

  private stopSources(): void {
    this.tracks.forEach((track) => track.stop())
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
