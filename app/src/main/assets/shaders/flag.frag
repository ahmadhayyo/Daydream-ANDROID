#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
in vec2 vUV; in vec3 vN;
uniform vec3 uGrade, uLit, uShadeI, uFogCol, uHaze;
uniform float uBright, uFog, uDesat, uDiffuse;
uniform vec2 uSize;
out vec4 o;
float starSD(vec2 p, float R){
  float an = 3.14159265/5.0;
  float bn = mod(atan(p.x,p.y) + an, 2.0*an) - an;
  vec2 q = length(p)*vec2(cos(bn), abs(sin(bn)));
  float r = R*0.382;
  vec2 V = vec2(R,0.0), I = vec2(r*cos(an), r*sin(an));
  vec2 qq = q - V, ed = I - V;
  float h = clamp(dot(qq,ed)/dot(ed,ed), 0., 1.);
  float d = length(qq - ed*h);
  float cr = ed.x*qq.y - ed.y*qq.x;
  return cr > 0.0 ? -d : d;
}
void main(){
  float u = vUV.x, v = vUV.y;
  vec3 green = vec3(0.07,0.36,0.22), white = vec3(0.86,0.86,0.84), black = vec3(0.115,0.12,0.14), red = vec3(0.62,0.06,0.10);
  vec3 c = mix(green, white, smoothstep(0.3333-0.003, 0.3333+0.003, v));
  c = mix(c, black, smoothstep(0.6667-0.003, 0.6667+0.003, v));
  float inWhite = step(0.3333, v)*step(v, 0.6667);
  float R = 0.108*uSize.y;
  float s = 1e3;
  for(int i=0;i<3;i++){
    float uc = 0.25 + 0.25*float(i);
    s = min(s, starSD(vec2((u-uc)*uSize.x*0.85, (v-0.5)*uSize.y), R));
  }
  float fw = fwidth(s)*1.2;
  c = mix(c, red, inWhite*smoothstep(fw, -fw, s));
  c *= 1.0 - 0.14*inWhite*smoothstep(fw*3.0, 0.0, abs(s));
  float seam = smoothstep(0.004, 0.0, abs(v-0.3333)) + smoothstep(0.004, 0.0, abs(v-0.6667));
  c *= 1.0 - 0.16*seam;
  c = mix(c, vec3(0.86), smoothstep(0.014, 0.0, u)*0.55);
  float weave = 0.5 + 0.5*sin(u*uSize.x*2.6)*sin(v*uSize.y*2.6);
  c *= 0.965 + 0.035*weave;

  vec3 nn = normalize(vN);
  vec3 Ld = normalize(vec3(-0.62,-0.22,0.75));
  float wrap = clamp(dot(nn, Ld)*0.5 + 0.5, 0.0, 1.0);
  wrap = smoothstep(0.12, 0.95, mix(0.55, wrap, uDiffuse));
  vec3 illum = mix(uShadeI, uLit, wrap);
  c = c*illum + pow(1.0 - abs(nn.z), 3.0)*0.045*uLit;

  float lum = dot(c, vec3(.299,.587,.114));
  c = mix(vec3(lum), c, 1.0 - uDesat*0.9);
  c *= uGrade*uBright;
  c = mix(c, uHaze*uGrade*uBright, 0.07 + 0.10*uFog);
  c = mix(c, uFogCol, clamp(uFog*0.55, 0., 0.8));
  float edge = smoothstep(0.0, 0.012, u) * smoothstep(0.0, 0.020, v) * smoothstep(0.0, 0.020, 1.0 - v) * smoothstep(0.0, 0.010, 1.0 - u);
  o = vec4(c, mix(0.35, 1.0, edge));
}