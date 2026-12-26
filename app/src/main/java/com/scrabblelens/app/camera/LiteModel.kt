package com.scrabblelens.app.camera

import android.content.Context
import com.scrabblelens.app.hand.HandDetector
import com.scrabblelens.app.hand.Model
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.tensorflow.lite.Interpreter

/** Runs a .tflite network from the assets on the CPU. */
class LiteModel(context: Context, asset: String) : Model, Closeable {
    private val interpreter: Interpreter
    private val input: ByteBuffer
    private val outputs: List<ByteBuffer>

    init {
        val bytes = context.assets.open(asset).use { it.readBytes() }
        val model = floats(bytes.size).put(bytes)
        model.rewind()
        interpreter = Interpreter(model, Interpreter.Options().setNumThreads(2))
        input = floats(interpreter.getInputTensor(0).numBytes())
        outputs = List(interpreter.outputTensorCount) { floats(interpreter.getOutputTensor(it).numBytes()) }
    }

    override fun run(input: FloatArray): List<FloatArray> {
        this.input.rewind()
        this.input.asFloatBuffer().put(input)
        outputs.forEach { it.rewind() }
        interpreter.runForMultipleInputsOutputs(
            arrayOf<Any>(this.input), outputs.withIndex().associate { (i, buffer) -> i to buffer as Any },
        )
        return outputs.map { buffer ->
            buffer.rewind()
            FloatArray(buffer.capacity() / 4).also { buffer.asFloatBuffer().get(it) }
        }
    }

    override fun close() = interpreter.close()

    private companion object {
        fun floats(bytes: Int): ByteBuffer = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())
    }
}

/** The hand detector with its networks; use and close it on one thread. */
class HandModels(context: Context) : Closeable {
    private val palms = LiteModel(context, "hand_detector.tflite")
    private val joints = LiteModel(context, "hand_joints.tflite")
    val detector = HandDetector(palms, joints)

    override fun close() {
        palms.close()
        joints.close()
    }
}
