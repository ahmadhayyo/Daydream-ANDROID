package com.hayo.aleppo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ColorSpace
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.os.Build
import android.os.SystemClock
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class CastleRenderer(private val ctx: Context, private val st: SceneState) : GLSurfaceView.Renderer {
    private companion object {
        const val IMG_W = 1512f
        const val IMG_H = 2688f
        const val POLE_X = 985f
        const val POLE_BASE = 1078f
        const val FLAG_W = 106f
        const val FLAG_H = 70f
        const val FLAG_X = 985.4f
        const val FLAG_Y = 868f
        const val NX = 72
        const val NY = 24
    }

    private lateinit var scene: Prog
    private lateinit var flag: Prog
    private lateinit var post: Prog
    private var texColor = 0
    private var texData = 0
    private var texVeg = 0
    private var texFg = 0
    private var quadVbo = 0
    private var flagVbo = 0
    private var flagIbo = 0
    private var flagIdx = 0
    private var fbo = 0
    private var fboTex = 0
    private var w = 1
    private var h = 1
    private var last = 0.0
    private var poleDepth = 0.2f

    private fun asset(name: String): String = ctx.assets.open(name).bufferedReader().use { it.readText() }

    private fun floatBuf(a: FloatArray) = ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().also { it.put(a); it.position(0) }

    private fun loadTex(name: String, readPole: Boolean = false): Int {
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inPremultiplied = false
            if (Build.VERSION.SDK_INT >= 26) inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
        }
        val bmp = ctx.assets.open("tex/$name").use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw RuntimeException("cannot decode $name")
        if (readPole) {
            val px = (POLE_X * bmp.width / IMG_W).toInt().coerceIn(0, bmp.width - 1)
            val py = ((POLE_BASE + 6f) * bmp.height / IMG_H).toInt().coerceIn(0, bmp.height - 1)
            poleDepth = Color.red(bmp.getPixel(px, py)) / 255f
        }
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        bmp.recycle()
        return ids[0]
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        scene = GLU.program(asset("shaders/quad.vert"), asset("shaders/scene.frag"), "scene")
        flag = GLU.program(asset("shaders/flag.vert"), asset("shaders/flag.frag"), "flag")
        post = GLU.program(asset("shaders/quad.vert"), asset("shaders/post.frag"), "post")
        texColor = loadTex("castle.jpg")
        texData = loadTex("data.png", true)
        texVeg = loadTex("veg.png")
        texFg = loadTex("fg.png")

        val ids = IntArray(3)
        GLES30.glGenBuffers(3, ids, 0)
        quadVbo = ids[0]; flagVbo = ids[1]; flagIbo = ids[2]
        val q = floatBuf(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 32, q, GLES30.GL_STATIC_DRAW)

        val uv = FloatArray((NX + 1) * (NY + 1) * 2)
        var k = 0
        for (j in 0..NY) for (i in 0..NX) { uv[k++] = i.toFloat() / NX; uv[k++] = j.toFloat() / NY }
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, flagVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, uv.size * 4, floatBuf(uv), GLES30.GL_STATIC_DRAW)

        val idx = ShortArray(NX * NY * 6)
        var m = 0
        for (j in 0 until NY) for (i in 0 until NX) {
            val a = j * (NX + 1) + i
            val b = a + 1
            val c = a + NX + 1
            val d = c + 1
            idx[m++] = a.toShort(); idx[m++] = b.toShort(); idx[m++] = c.toShort()
            idx[m++] = b.toShort(); idx[m++] = d.toShort(); idx[m++] = c.toShort()
        }
        flagIdx = idx.size
        val ib = ByteBuffer.allocateDirect(idx.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().also { it.put(idx); it.position(0) }
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, flagIbo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, idx.size * 2, ib, GLES30.GL_STATIC_DRAW)

        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        last = SystemClock.elapsedRealtimeNanos() / 1e9
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        w = max(1, width); h = max(1, height)
        if (fbo != 0) { GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0); GLES30.glDeleteTextures(1, intArrayOf(fboTex), 0) }
        val t = IntArray(1)
        GLES30.glGenTextures(1, t, 0)
        fboTex = t[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fboTex)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        val f = IntArray(1)
        GLES30.glGenFramebuffers(1, f, 0)
        fbo = f[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, fboTex, 0)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    private fun drawQuad(p: Prog) {
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
        val l = p.attr("aPos")
        GLES30.glEnableVertexAttribArray(l)
        GLES30.glVertexAttribPointer(l, 2, GLES30.GL_FLOAT, false, 0, 0)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisableVertexAttribArray(l)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = SystemClock.elapsedRealtimeNanos() / 1e9
        val dt = min(0.1f, (now - last).toFloat())
        last = now
        val f = st.update(now, dt)
        val tt = (now % 3600.0).toFloat()

        val aspect = w.toFloat() / h
        val imgA = IMG_W / IMG_H
        val sx = min(1f, aspect / imgA)
        val sy = min(1f, imgA / aspect)
        val cy = (0.5f + 0.07f * sin(now * 0.04).toFloat()).coerceIn(sy * 0.45f, 1f - sy * 0.45f)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glViewport(0, 0, w, h)

        val s = scene
        GLES30.glUseProgram(s.id)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texColor); s.i("uColor", 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texData); s.i("uData", 1)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texVeg); s.i("uVeg", 2)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texFg); s.i("uFG", 3)
        s.f2("uRes", w.toFloat(), h.toFloat()); s.f2("uScale", sx, sy); s.f2("uCenter", 0.5f, cy); s.f2("uTilt", f.tiltX, f.tiltY)
        s.f("uT", tt)
        s.f("uCloud", f.cloud); s.f("uRain", f.rain); s.f("uSnow", f.snow); s.f("uFog", f.fog)
        s.f("uWind", f.wind); s.f("uAccum", f.accum); s.f("uWet", f.wet); s.f("uNight", f.night)
        s.f("uFlash", f.flash); s.f("uBirds", f.birds)
        s.f("uSkyReplace", f.skyReplace); s.f("uDesat", f.desat); s.f("uBright", f.bright)
        s.f("uLamp", f.lamp); s.f("uPeople", f.people); s.f("uPoleDepth", poleDepth); s.f("uLights", f.lights)
        s.f("uPrecip", f.precip); s.f2("uSunPos", f.sunX, f.sunY); s.f("uSunAmt", f.sunAmt); s.f("uSunAlt", f.sunAlt)
        s.f("uShadow", f.shadow); s.f("uWindX", f.windX); s.f("uGust", f.gust); s.f("uPar", SceneState.PAR)
        s.f("uSmoke", f.smoke); s.f("uMoonPhase", f.moonPhase); s.f("uBoltX", f.boltX); s.f("uBoltOn", f.boltOn)
        s.f3("uSkyTop", f.skyTop); s.f3("uSkyHor", f.skyHor); s.f3("uGrade", f.grade)
        s.f3("uCloudCol", f.cloudCol); s.f3("uFogCol", f.fogCol)
        drawQuad(s)

        val fl = flag
        GLES30.glUseProgram(fl.id)
        val shx = f.tiltX * (poleDepth - 0.40f) * SceneState.PAR
        val shy = f.tiltY * (poleDepth - 0.40f) * SceneState.PAR
        fl.f2("uRes", w.toFloat(), h.toFloat()); fl.f2("uScale", sx, sy); fl.f2("uCenter", 0.5f, cy); fl.f2("uShift", shx, shy)
        fl.f2("uImg", IMG_W, IMG_H); fl.f2("uHoist", FLAG_X, FLAG_Y); fl.f2("uSize", FLAG_W, FLAG_H)
        fl.f("uT", tt); fl.f("uWind", f.wind); fl.f("uGust", f.gust); fl.f("uDirX", f.dirX)
        fl.f3("uGrade", f.grade); fl.f("uBright", f.bright); fl.f3("uLit", 1.13f, 1.01f, 0.82f); fl.f3("uShadeI", 0.50f, 0.40f, 0.31f)
        fl.f3("uHaze", f.skyHor); fl.f("uDesat", f.desat); fl.f("uDiffuse", f.diffuse)
        fl.f("uFog", f.fog); fl.f3("uFogCol", f.fogCol)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, flagVbo)
        val al = fl.attr("aUV")
        GLES30.glEnableVertexAttribArray(al)
        GLES30.glVertexAttribPointer(al, 2, GLES30.GL_FLOAT, false, 0, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, flagIbo)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, flagIdx, GLES30.GL_UNSIGNED_SHORT, 0)
        GLES30.glDisableVertexAttribArray(al)
        GLES30.glDisable(GLES30.GL_BLEND)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fboTex)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glViewport(0, 0, w, h)
        val p = post
        GLES30.glUseProgram(p.id)
        p.i("uScene", 0); p.f2("uRes", w.toFloat(), h.toFloat()); p.f("uT", tt)
        p.f("uLensR", f.lensR); p.f("uLensS", f.lensS)
        drawQuad(p)
    }
}
