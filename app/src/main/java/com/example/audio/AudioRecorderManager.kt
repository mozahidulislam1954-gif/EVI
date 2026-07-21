package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AudioRecorderManager {

    private var audioRecord: AudioRecord? = null
    private var isRecording = false
    private val sampleRate = 16000
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT
    private val bufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat) * 2

    private val _audioFlow = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    val audioFlow = _audioFlow.asSharedFlow()
    
    private val _amplitudeFlow = MutableSharedFlow<Float>(extraBufferCapacity = 64)
    val amplitudeFlow = _amplitudeFlow.asSharedFlow()

    @SuppressLint("MissingPermission")
    fun startRecording() {
        if (isRecording) return
        
        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            channelConfig,
            audioFormat,
            bufferSize
        )

        audioRecord?.startRecording()
        isRecording = true

        Thread {
            val buffer = ByteArray(bufferSize)
            while (isRecording) {
                val readResult = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                if (readResult > 0) {
                    val pcmData = buffer.copyOf(readResult)
                    _audioFlow.tryEmit(pcmData)
                    
                    // Calculate amplitude for UI waveform and wake word detection
                    val shorts = ShortArray(readResult / 2)
                    ByteBuffer.wrap(pcmData).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
                    var maxAmplitude = 0
                    for (s in shorts) {
                        val v = Math.abs(s.toInt())
                        if (v > maxAmplitude) maxAmplitude = v
                    }
                    val currentAmp = maxAmplitude / 32767f
                    _amplitudeFlow.tryEmit(currentAmp)
                    com.example.AppState.amplitude.value = currentAmp
                }
            }
        }.start()
    }

    fun stopRecording() {
        isRecording = false
        audioRecord?.stop()
        audioRecord?.release()
        audioRecord = null
    }
}
