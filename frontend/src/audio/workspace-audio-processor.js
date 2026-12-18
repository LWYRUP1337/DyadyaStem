import { SoundTouchProcessorBase, STANDARD_PARAMETER_DESCRIPTORS } from '@soundtouchjs/worklet-base'

class WorkspaceAudioProcessor extends SoundTouchProcessorBase {
  static get parameterDescriptors() {
    return [
      ...STANDARD_PARAMETER_DESCRIPTORS,
      { name: 'seekRevision', defaultValue: 0, automationRate: 'k-rate' },
      { name: 'scrubbing', defaultValue: 0, minValue: 0, maxValue: 1, automationRate: 'k-rate' },
    ]
  }

  lastRevision = 0
  lastDirect = false

  constructor(options) {
    super('[WorkspaceAudioProcessor]', {
      sampleRate,
      sampleBufferType: options.processorOptions?.sampleBufferType ?? 'circular',
    })
  }

  process(inputs, outputs, parameters) {
    const revision = parameters.seekRevision[0]
    // AudioParams and source starts share the audio clock. Clear before feeding the new block.
    const direct = parameters.scrubbing[0] === 1 || (
      parameters.playbackRate[0] === 1 &&
      parameters.pitch[0] === 1 &&
      parameters.pitchSemitones[0] === 0
    )

    if (!direct && (revision !== this.lastRevision || this.lastDirect)) {
      // A fresh DSP pipeline also drops the interpolation kernel's sample history.
      this._pipe = this._pipe.clone()
    }
    this.lastRevision = revision
    this.lastDirect = direct

    if (!direct) return super.process(inputs, outputs, parameters)

    const input = inputs[0]
    const output = outputs[0]
    for (let index = 0; index < output.length; index++) {
      const channel = input?.[index] ?? input?.[0]
      if (channel) output[index].set(channel)
      else output[index].fill(0)
    }
    return true
  }

  onProcessComplete() {}
}

// SoundTouchNode uses this processor name when it is constructed.
registerProcessor('soundtouch-processor', WorkspaceAudioProcessor)
