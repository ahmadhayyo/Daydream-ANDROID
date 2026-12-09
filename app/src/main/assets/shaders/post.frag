#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
uniform sampler2D uScene;
uniform vec2 uRes;
uniform float uT, uLensR, uLensS;
out vec4 o;
const float TC = 36.0;
float S(float a, float b, float x){ float t = clamp((x-a)/(b-a), 0.0, 1.0); return t*t*(3.0-2.0*t); }
float h21(vec2 p){ vec3 p3 = fract(vec3(p.xyx)*.1031); p3 += dot(p3, p3.yzx+33.33); return fract((p3.x+p3.y)*p3.z); }
vec2 h22(vec2 p){ vec3 p3 = fract(vec3(p.xyx)*vec3(.1031,.1030,.0973)); p3 += dot(p3, p3.yzx+33.33); return fract((p3.xx+p3.yz)*p3.zy); }
struct Lens { vec2 disp; float mask; float spec; float rim; float flake; float clear; };
const vec3 LDIR = vec3(-0.5, 0.6, 0.62);

void shadeBead(vec2 rel, float r, float ins, inout Lens L, float cellMul){
  vec2 rv = rel/r;
  vec3 nrm = vec3(rv, sqrt(max(0.0, 1.0 - dot(rv, rv))));
  L.disp += -rel*cellMul*0.9*ins;
  L.mask = max(L.mask, ins);
  L.spec += pow(max(dot(nrm, normalize(LDIR)), 0.0), 26.0)*ins;
  L.rim = max(L.rim, ins*pow(1.0 - nrm.z, 2.0));
}

void beads(vec2 uv, float cyc, float gate, float dens, float cell, float rmin, float rmax, float seed, float wipeA, inout Lens L){
  vec2 g = uv/cell; vec2 id = floor(g); vec2 f = fract(g) - 0.5;
  vec2 hs = h22(id + seed + cyc*1.37);
  float on = step(hs.x, dens);
  float birth = S(hs.y*0.85, hs.y*0.85 + 0.10, gate);
  vec2 pos = (h22(id + seed + 7.7) - 0.5)*0.45;
  float r = min(mix(rmin, rmax, fract(hs.x*7.3 + hs.y))/cell, 0.26);
  vec2 rel = f - pos;
  float ins = S(r, r*0.88, length(rel))*on*birth*wipeA;
  if(ins <= 0.0) return;
  shadeBead(rel*cell, r*cell, ins, L, 1.0);
}

void runDrops(vec2 uv, float tc, float cyc, float dens, float cw, float seed, float wipeA, inout Lens L){
  float cxn = uv.x/cw; float colI = floor(cxn); float fx = (cxn - colI - 0.5)*cw;
  vec2 hs = h22(vec2(colI, cyc*3.17 + seed));
  if(hs.x > dens) return;
  float age = tc - hs.y*0.72*TC;
  if(age < 0.0) return;
  float yStart = 0.20 + 0.78*h21(vec2(colI, seed + 5.1 + cyc));
  float spd = 0.010 + 0.028*h21(vec2(colI, seed + 8.2));
  float ph0 = hs.x*40.0;
  float fall = spd*(age + 0.9*(sin(age*0.55 + ph0) - sin(ph0)));
  float yPos = yStart - fall;
  if(yPos < -0.02) return;
  float wig = (hs.y - 0.5)*0.30*cw;
  float y = uv.y;
  float xc = wig + 0.22*cw*sin(y*28.0 + ph0);
  float xd = wig + 0.22*cw*sin(yPos*28.0 + ph0);
  float tt = clamp((y - yPos)/max(yStart - yPos, 1e-4), 0.0, 1.0);
  float tr = S(0.0016, 0.0004, abs(fx - xc))*step(yPos, y)*step(y, yStart)*(0.35 + 0.65*(1.0 - tt))*wipeA;
  L.clear = max(L.clear, tr);
  L.spec += tr*0.10;
  L.disp += vec2(tr*0.0009*sign(fx - xc + 1e-5), 0.0);
  float rd = 0.0065 + 0.005*h21(vec2(colI, seed + 2.2));
  vec2 rel = vec2(fx - xd, (y - yPos)*0.82);
  float ins = S(rd, rd*0.86, length(rel))*wipeA;
  if(ins > 0.0) shadeBead(rel, rd, ins, L, 1.0);
}

void flakes(vec2 uv, float tc, float cyc, float dens, float cell, float rmin, float rmax, float seed, float wipeA, inout Lens L){
  vec2 g = uv/cell; vec2 id = floor(g); vec2 f = fract(g) - 0.5;
  vec2 hs = h22(id + seed + cyc*1.91);
  if(hs.x > dens) return;
  float life = (tc - hs.y*0.74*TC)/(7.0 + 6.0*h21(id + seed + 4.4));
  if(life < 0.0 || life > 1.0) return;
  vec2 pos = (h22(id + seed + 7.7) - 0.5)*0.40;
  float r = min(mix(rmin, rmax, fract(hs.x*5.1 + hs.y))/cell, 0.26);
  vec2 rel = f - pos;
  float d = length(rel);
  float ang = atan(rel.y, rel.x);
  float shp = r*(0.78 + 0.13*sin(ang*6.0 + hs.y*6.28) + 0.07*sin(ang*11.0 + hs.x*9.0));
  float flakeA = S(0.0, 0.06, life)*(1.0 - S(0.40, 0.75, life));
  float beadA = S(0.35, 0.60, life)*(1.0 - S(0.85, 1.0, life));
  L.flake = max(L.flake, S(shp, shp*0.30, d)*flakeA*wipeA);
  float ins = S(r*0.75, r*0.62, d)*beadA*wipeA;
  if(ins > 0.0) shadeBead(rel*cell, r*cell*0.75, ins, L, 1.0);
}

void main(){
  vec2 uvS = gl_FragCoord.xy/uRes;
  float Ar = uRes.x/uRes.y;
  vec2 uv = vec2(uvS.x*Ar, uvS.y);
  float cyc = floor(uT/TC); float tc = uT - cyc*TC; float ph = tc/TC;
  float gate = clamp(ph/0.78, 0.0, 1.0);
  float yTop = 1.0 - uvS.y;
  float wy = clamp((ph - 0.86)/0.06, 0.0, 1.0);
  float wipeA = ph < 0.86 ? 1.0 : (ph < 0.92 ? S(wy - 0.012, wy + 0.012, yTop) : 0.0);
  Lens L; L.disp = vec2(0.0); L.mask = 0.0; L.spec = 0.0; L.rim = 0.0; L.flake = 0.0; L.clear = 0.0;
  float rain = uLensR, snow = uLensS;
  if(rain > 0.01){
    beads(uv, cyc, gate, 0.90*rain, 0.014, 0.0022, 0.0046, 1.0, wipeA, L);
    beads(uv, cyc, gate, 0.60*rain, 0.050, 0.0050, 0.0105, 2.0, wipeA, L);
    beads(uv, cyc, gate, 0.22*rain, 0.140, 0.0120, 0.0220, 3.0, wipeA, L);
    runDrops(uv, tc, cyc, 0.50*rain, 0.040, 1.0, wipeA, L);
    runDrops(uv, tc, cyc, 0.45*rain, 0.052, 2.0, wipeA, L);
    runDrops(uv, tc, cyc, 0.40*rain, 0.068, 3.0, wipeA, L);
  }
  if(snow > 0.01){
    flakes(uv, tc, cyc, 0.55*snow, 0.060, 0.0045, 0.0110, 4.0, wipeA, L);
    flakes(uv, tc, cyc, 0.30*snow, 0.150, 0.0130, 0.0250, 5.0, wipeA, L);
    beads(uv, cyc, gate, 0.20*snow, 0.050, 0.0030, 0.0070, 6.0, wipeA, L);
  }
  float mist = clamp(rain*0.9 + snow*0.55, 0.0, 1.0)*wipeA;
  float ridge = (ph > 0.86 && ph < 0.92) ? S(0.010, 0.0, abs(yTop - wy)) : 0.0;
  L.disp.y -= ridge*0.006;
  vec2 mic = (h22(floor(gl_FragCoord.xy/2.0)) - 0.5)*0.0009*mist;
  vec2 suv = uvS + (L.disp + mic)/vec2(Ar, 1.0);
  float lod = mix(2.2*mist, 0.4, clamp(L.mask + L.clear*0.8 + ridge, 0.0, 1.0));
  vec3 c = textureLod(uScene, suv, lod).rgb;
  float lumS = dot(c, vec3(.299,.587,.114));
  c *= 1.0 - L.rim*0.40;
  c += L.spec*(0.20 + 1.1*lumS)*0.55;
  float lb = dot(textureLod(uScene, uvS, 5.0).rgb, vec3(.299,.587,.114));
  c = mix(c, vec3(0.93,0.96,1.0)*(0.38 + 0.80*lb), L.flake*0.85);
  c += ridge*0.10*(0.3 + lumS);
  vec3 bl = textureLod(uScene, uvS, 4.5).rgb;
  c += max(bl - 0.62, 0.0)*0.45;
  o = vec4(c, 1.0);
}