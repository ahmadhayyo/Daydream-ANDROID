package com.hayo.aleppo

import android.opengl.GLES30
import android.util.Log
import kotlin.math.max
import kotlin.math.min

fun clamp(x: Float, a: Float = 0f, b: Float = 1f): Float = min(b, max(a, x))

fun smooth(a: Float, b: Float, x: Float): Float {
    val t = clamp((x - a) / (b - a))
    return t * t * (3f - 2f * t)
}

fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t

fun mix3(a: FloatArray, b: FloatArray, t: Float): FloatArray =
    floatArrayOf(mix(a[0], b[0], t), mix(a[1], b[1], t), mix(a[2], b[2], t))

fun mul3(a: FloatArray, s: Float): FloatArray = floatArrayOf(a[0] * s, a[1] * s, a[2] * s)

fun v3(a: Float, b: Float, c: Float): FloatArray = floatArrayOf(a, b, c)

class Prog(val id: Int) {
    private val cache = HashMap<String, Int>()

    private fun loc(n: String): Int = cache.getOrPut(n) { GLES30.glGetUniformLocation(id, n) }

    fun f(n: String, v: Float) = GLES30.glUniform1f(loc(n), v)
    fun f2(n: String, a: Float, b: Float) = GLES30.glUniform2f(loc(n), a, b)
    fun f3(n: String, v: FloatArray) = GLES30.glUniform3f(loc(n), v[0], v[1], v[2])
    fun f3(n: String, a: Float, b: Float, c: Float) = GLES30.glUniform3f(loc(n), a, b, c)
    fun i(n: String, v: Int) = GLES30.glUniform1i(loc(n), v)
    fun attr(n: String): Int = GLES30.glGetAttribLocation(id, n)
}

object GLU {
    private fun compile(type: Int, src: String, tag: String): Int {
        val s = GLES30.glCreateShader(type)
        GLES30.glShaderSource(s, src)
        GLES30.glCompileShader(s)
        val ok = IntArray(1)
        GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(s)
            Log.e("Aleppo", "Shader $tag failed: $log")
            GLES30.glDeleteShader(s)
            throw RuntimeException("Shader $tag: $log")
        }
        return s
    }

    fun program(vs: String, fs: String, tag: String): Prog {
        val v = compile(GLES30.GL_VERTEX_SHADER, vs, "$tag.vert")
        val f = compile(GLES30.GL_FRAGMENT_SHADER, fs, "$tag.frag")
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, v)
        GLES30.glAttachShader(p, f)
        GLES30.glLinkProgram(p)
        val ok = IntArray(1)
        GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(p)
            Log.e("Aleppo", "Link $tag failed: $log")
            throw RuntimeException("Link $tag: $log")
        }
        return Prog(p)
    }
}
