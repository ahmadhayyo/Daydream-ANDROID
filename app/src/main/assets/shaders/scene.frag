#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
uniform sampler2D uColor, uData, uVeg, uFG;
uniform vec2 uRes, uScale, uTilt, uCenter;
uniform float uT, uCloud, uRain, uSnow, uFog, uWind, uAccum, uWet, uNight, uFlash, uBirds, uSun, uSkyReplace, uDesat, uBright, uLamp, uPeople, uShadow, uPoleDepth, uLights, uPrecip, uSunAmt, uSunAlt, uWindX, uGust, uPar, uSmoke, uMoonPhase, uBoltX, uBoltOn;
uniform vec2 uSunPos;
uniform vec3 uSkyTop, uSkyHor, uGrade, uCloudCol, uFogCol;
out vec4 o;

float hash11(float p){ p = fract(p*.1031); p *= p+33.33; p *= p+p; return fract(p); }
float hash21(vec2 p){ vec3 p3 = fract(vec3(p.xyx)*.1031); p3 += dot(p3, p3.yzx+33.33); return fract((p3.x+p3.y)*p3.z); }
vec2 hash22(vec2 p){ vec3 p3 = fract(vec3(p.xyx)*vec3(.1031,.1030,.0973)); p3 += dot(p3, p3.yzx+33.33); return fract((p3.xx+p3.yz)*p3.zy); }
float vnoise(vec2 p){ vec2 i=floor(p), f=fract(p); f=f*f*(3.-2.*f);
  return mix(mix(hash21(i),hash21(i+vec2(1,0)),f.x), mix(hash21(i+vec2(0,1)),hash21(i+vec2(1,1)),f.x), f.y); }
float fbm(vec2 p){ float a=.5, s=0.; for(int i=0;i<5;i++){ s+=a*vnoise(p); p=p*2.03+vec2(17.3,9.1); a*=.5; } return s; }

vec4 cloudLayer(vec2 e, float t, float speed, float scale, float cover, vec3 litCol){
  vec2 q = vec2(e.x*scale - t*speed, e.y*scale*1.7);
  float n = fbm(q);
  float m = smoothstep(1.0-cover, 1.0-cover+0.30, n*1.28);
  float n2 = fbm(q + vec2(-0.06,-0.05));
  float light = clamp((n-n2)*5.5 + 0.60, 0., 1.);
  vec3 c = mix(litCol*0.52, litCol, light);
  return vec4(c, m);
}

float sdSeg(vec2 p, vec2 a, vec2 b){ vec2 pa=p-a, ba=b-a; float h=clamp(dot(pa,ba)/dot(ba,ba),0.,1.); return length(pa-ba*h); }

float birdShape(vec2 q, float ph, float fa){
  float ax = abs(q.x);
  if(ax > 1.15 || abs(q.y) > 1.2) return 0.0;
  float flapY = fa*0.62*sin(ph - ax*1.5)*pow(ax,1.15);
  float glide = 0.20*ax*(1.0-fa*0.6) - 0.05*ax*ax;
  float yc = -flapY - glide;
  float th = 0.075*(1.0-ax*0.80) + 0.014;
  float d = abs(q.y - yc);
  float wing = smoothstep(th, th*0.30, d) * step(ax,1.0);
  float body = smoothstep(0.17, 0.05, length(vec2(q.x*1.7, q.y*0.9)));
  return max(wing, body*0.95);
}

float rainLayer(vec2 e, float t, float cols, float vy, float slant, float dens, float seed){
  float cellH = 1.0/(cols*0.11);
  vec2 p = vec2((e.x - e.y*slant)*cols, e.y/cellH);
  float vm = 0.85 + 0.30*hash11(floor(p.x) + seed*11.0);
  p.y -= t*vy*vm/cellH;
  vec2 id = floor(p), f = fract(p);
  float h = hash21(id + seed);
  float cx = 0.15 + 0.70*hash21(id + seed + 3.1);
  float len = 0.30 + 0.55*hash21(id + seed + 7.7);
  float wdt = clamp(cols/1500.0, 0.02, 0.12);
  float inS = step(f.y, len);
  float lead = smoothstep(0.0, 1.0, f.y/len);
  return smoothstep(wdt, 0.0, abs(f.x - cx)) * inS * (0.25 + 0.75*lead) * step(h, dens);
}

float snowLayer(vec2 e, float t, float cells, float vy, float wind, float dens, float seed, float soft, float ang){
  float ca = cos(ang), sa = sin(ang);
  vec2 vel = vec2(wind, vy)*t*cells;
  vec2 q = e*cells - vel;
  q.x += cells*(0.010 + 0.030*abs(wind))*sin(e.y*5.0 + t*0.5 + seed);
  vec2 pp = vec2(ca*q.x - sa*q.y, sa*q.x + ca*q.y);
  vec2 id = floor(pp), f = fract(pp);
  vec2 h = hash22(id + seed);
  vec2 c = vec2(0.5 + 0.28*sin(t*(0.7+h.x*0.9) + h.y*6.283), 0.5 + 0.22*cos(t*(0.5+h.y*0.8) + h.x*6.283));
  float r = 0.10 + 0.16*hash21(id + seed + 9.0);
  float d = length(f - c);
  float a = smoothstep(r, r*soft, d);
  return a * step(h.x, dens) * (0.55 + 0.45*hash21(id + seed + 2.2));
}

const int NL = 26;
const vec4 LP[NL] = vec4[NL](vec4(0.507,0.535,0.014,0.045),vec4(0.552,0.535,0.014,0.045),vec4(0.604,0.535,0.014,0.045),vec4(0.69,0.535,0.014,0.045),vec4(0.738,0.535,0.014,0.045),vec4(0.814,0.535,0.014,0.045),vec4(0.863,0.535,0.014,0.045),vec4(0.53,0.62,0.07,0.13),vec4(0.66,0.62,0.07,0.13),vec4(0.78,0.62,0.07,0.13),vec4(0.9,0.62,0.07,0.13),vec4(0.64,0.585,0.03,0.05),vec4(0.1,0.846,0.045,0.13),vec4(0.19,0.846,0.045,0.13),vec4(0.26,0.846,0.04,0.12),vec4(0.122,0.78,0.015,0.03),vec4(0.331,0.854,0.022,0.11),vec4(0.418,0.835,0.022,0.11),vec4(0.493,0.8,0.02,0.1),vec4(0.559,0.74,0.018,0.09),vec4(0.616,0.683,0.016,0.08),vec4(0.8,0.735,0.05,0.07),vec4(0.665,0.79,0.045,0.06),vec4(0.9,0.6,0.04,0.06),vec4(0.56,0.91,0.05,0.05),vec4(0.74,0.89,0.05,0.05));
const vec3 LC[NL] = vec3[NL](vec3(0.950,0.570,0.152),vec3(0.950,0.570,0.152),vec3(0.950,0.570,0.152),vec3(0.950,0.570,0.152),vec3(0.950,0.570,0.152),vec3(0.950,0.570,0.152),vec3(0.950,0.570,0.152),vec3(0.550,0.330,0.088),vec3(0.500,0.300,0.080),vec3(0.550,0.330,0.088),vec3(0.450,0.270,0.072),vec3(0.102,0.722,0.612),vec3(0.800,0.480,0.128),vec3(0.700,0.420,0.112),vec3(0.084,0.595,0.504),vec3(0.900,0.702,0.360),vec3(0.102,0.722,0.612),vec3(0.850,0.510,0.136),vec3(0.096,0.680,0.576),vec3(0.800,0.480,0.128),vec3(0.090,0.637,0.540),vec3(1.000,0.600,0.160),vec3(0.900,0.540,0.144),vec3(0.800,0.480,0.128),vec3(0.700,0.420,0.112),vec3(0.700,0.420,0.112));

void main(){
  vec2 p = gl_FragCoord.xy / uRes; p.y = 1.0 - p.y;
  vec2 uv = (p-0.5)*uScale*0.90 + uCenter;
  vec2 uvs = uv;
  for(int i=0;i<5;i++){ float dd = texture(uData, uvs).r; uvs = uv + uTilt*(dd-0.40)*uPar; }
  vec3 dat = texture(uData, uvs).rgb;
  float depth = dat.r, sky = dat.g, snowW = dat.b;
  vec3 aux = texture(uVeg, uvs).rgb; float veg = aux.r; float pg = aux.g;
  vec2 e = vec2(uvs.x*0.5625, uvs.y);

  vec2 sw = vec2(sin(uT*1.9 + uvs.y*60. + uvs.x*35.), sin(uT*1.4 + uvs.x*50. + 1.3))*veg*0.0011*(0.3+uWind*1.3);
  sw.x += uWindX*veg*0.0007*uWind*(0.6 + 0.8*uGust);
  vec3 wl = vec3(.299,.587,.114);
  vec3 ssrc = texture(uColor, uvs).rgb;
  vec3 src = texture(uFG, uvs + sw).rgb;
  float lum0 = dot(src, wl);
  vec3 sg = mix(vec3(dot(ssrc, wl)), ssrc, 1.0-uDesat) * uGrade*uBright;

  // grade (day / night / overcast)
  vec3 col = mix(vec3(lum0), src, 1.0-uDesat);
  col *= uGrade*uBright;

  // relief: depth-based ambient occlusion, rim light on near silhouettes, cloud shadows
  float aoS = 0.0;
  for(int i=0;i<8;i++){
    float ai = 0.785398*float(i);
    vec2 off = vec2(cos(ai), sin(ai))*(i < 4 ? 6.0 : 15.0)/vec2(1512., 2688.);
    aoS += max(0.0, texture(uData, uvs+off).r - depth - 0.015)*(i < 4 ? 1.0 : 0.6);
  }
  col *= 1.0 - clamp(aoS*0.9, 0.0, 0.55)*(1.0-sky)*0.9;
  float ddx = texture(uData, uvs+vec2(4.0/1512., 0.)).r - texture(uData, uvs-vec2(4.0/1512., 0.)).r;
  float rim = smoothstep(0.03, 0.14, max(0.0, -ddx))*(1.0-sky);
  col += mix(vec3(1.0,0.82,0.55), vec3(1.0,0.97,0.92), smoothstep(0.1, 0.6, uSunAlt))*rim*0.16*(0.30 + uSunAmt)*(1.0 - uNight);
  {
    float cdr = uWindX >= 0.0 ? 1.0 : -1.0;
    vec2 sq = vec2((e.x*0.8 - uT*(0.006 + 0.010*uWind)*cdr*(0.4 + 0.6*abs(uWindX))*0.8)*1.6 + e.y*0.35, e.y*2.4);
    float nsh = fbm(sq + 5.0);
    float cvr = clamp(uCloud, 0.0, 1.0);
    float cshadow = smoothstep(1.0 - cvr*0.95 - 0.04, 1.0 - cvr*0.95 + 0.10, nsh*1.25);
    col *= 1.0 - cshadow*0.30*(1.0 - uNight)*(1.0 - smoothstep(0.70, 1.0, cvr))*smoothstep(0.05, 0.20, cvr)*(1.0 - sky);
  }

  // snow cover builds up on upward-facing surfaces: flat ground first, then ledges and wall tops
  float nz = fbm(uvs*vec2(55.,98.));
  vec2 px = vec2(5.0/1512.0, 5.0/2688.0);
  float lm = 0.25*(dot(texture(uFG, uvs+vec2(px.x,0.)).rgb,wl)+dot(texture(uFG, uvs-vec2(px.x,0.)).rgb,wl)+dot(texture(uFG, uvs+vec2(0.,px.y)).rgb,wl)+dot(texture(uFG, uvs-vec2(0.,px.y)).rgb,wl));
  float hiL = lum0 - lm;
  col *= 1.0 + clamp(hiL*1.6, -0.28, 0.28)*(1.0-sky);
  vec2 py = vec2(0.0, 6.0/2688.0);
  float lv = lum0 - 0.5*(dot(texture(uFG, uvs+py).rgb,wl) + dot(texture(uFG, uvs-py).rgb,wl));
  float ledge = (clamp(lv*7.0, 0.0, 1.0)*smoothstep(0.12, 0.40, lum0) + max(hiL, 0.0)*2.0)*uAccum*1.15;
  float wallDust = uAccum*uAccum*0.22*nz;
  float sv = snowW*uAccum*1.15 + (nz-0.5)*0.70 + ledge*0.95 + wallDust - 0.14;
  float cov = smoothstep(0.30, 0.56, sv) * (1.0-sky) * smoothstep(0.05, 0.14, lum0);
  float shade = smoothstep(0.12, 0.75, lum0);
  vec3 snowCol = mix(vec3(0.60,0.67,0.80), vec3(0.97,0.98,1.0), shade) * uGrade*uBright*1.04;
  col = mix(col, snowCol, cov*0.94);
  col = mix(col, vec3(0.92,0.94,1.0)*uGrade*uBright, uAccum*0.10*(1.0-sky)*(1.0-cov));

  // rain: wet stone, puddles that fill low spots, drops rippling the water
  col *= 1.0 - uWet*0.22*(1.0-sky);
  float pn = fbm(uvs*vec2(24.,43.) + 3.7);
  float pthr = 0.64 - 0.20*uWet;
  float pud = smoothstep(pthr, pthr+0.05, pn) * pg * smoothstep(0.12, 0.45, uWet) * (1.0 - cov);
  float prim = pud*(1.0-pud)*4.0;
  vec3 refl = mix(uSkyHor, uSkyTop, 0.35)*uBright*0.85 + vec3(0.03);
  col = mix(col, col*0.50 + refl*0.55, pud*0.80);
  col *= 1.0 - prim*0.12;
  vec2 gp = uvs*vec2(80.,142.); vec2 gid = floor(gp); vec2 gf = fract(gp) - 0.5;
  float hh = hash21(gid); vec2 jit = (hash22(gid+1.7)-0.5)*0.45;
  float ph = fract(uT*(0.55+0.5*hh) + hh*7.0);
  float ringD = length(gf - jit);
  float ring = smoothstep(0.05, 0.0, abs(ringD - ph*0.46)) * (1.0-ph) * step(hh, 0.30+0.55*uRain) * step(0.01, uRain);
  col += ring*vec3(0.85,0.92,1.0)*0.34*(pud + 0.20*pg*uWet)*uRain*(1.0-sky);

  // architectural floodlighting at night: amber washes from below, teal inside the arches
  if(uLights > 0.01){
    vec3 acc = vec3(0.0), core = vec3(0.0);
    for(int i=0;i<NL;i++){
      vec2 d = uvs - LP[i].xy;
      float dx = d.x/LP[i].z;
      float up = d.y < 0.0 ? exp(d.y/LP[i].w) : exp(-d.y/(LP[i].w*0.22));
      acc += LC[i]*exp(-dx*dx)*up*(1.0 + 0.03*sin(uT*2.3 + float(i)*1.7));
      vec2 de = vec2(d.x*0.5625, d.y);
      core += LC[i]*0.00004/(dot(de,de)+0.00004);
    }
    col += acc*(0.30 + 1.6*lum0)*(1.0-sky)*uLights*0.88;
    col += core*uLights*0.55*(1.0-sky);
  }

  // sky
  float gy = smoothstep(0.0, 0.52, uvs.y);
  vec3 procSky = mix(uSkyTop, uSkyHor, gy);
  vec3 skyCol = mix(sg, procSky, uSkyReplace);
  vec2 mpS = vec2(0.2*0.5625*1.9, 0.11);
  float mdS = length(e - mpS);
  if(uNight > 0.05){
    float night3 = smoothstep(0.20, 0.85, uNight);
    float alt = smoothstep(0.52, 0.14, uvs.y);
    float pol = 1.0 - 0.60*exp(-pow((uvs.x-0.10)/0.30, 2.0))*smoothstep(0.18, 0.50, uvs.y);
    float illum0 = 0.5*(1.0 - cos(uMoonPhase));
    float moonW = mix(1.0, smoothstep(0.015, 0.22, mdS), illum0);
    float clr = pow(clamp(1.0-uCloud, 0.0, 1.0), 1.5);
    vec2 pxuv = fwidth(uvs);
    float sg = max(pxuv.x, pxuv.y)*0.78;
    vec2 cells = vec2(125., 222.);
    vec2 gp = uvs*cells; vec2 gid = floor(gp); vec2 gfr = fract(gp);
    vec2 hh2 = hash22(gid + 31.7);
    vec2 dpS = (gfr - (0.30 + 0.40*hh2))/cells;
    float r2 = dot(dpS, dpS);
    float present = step(hash21(gid + 5.3), 0.30);
    float mag = pow(hash21(gid + 9.1), 6.0);
    float bS = 0.05 + 0.95*mag;
    float ht = hash21(gid + 2.2);
    vec3 tint = ht < 0.55 ? vec3(0.78,0.86,1.0) : (ht < 0.85 ? vec3(1.0,0.97,0.90) : vec3(1.0,0.78,0.58));
    float sc = 1.0 - 0.30*(0.5 + 0.5*sin(uT*(2.0 + 4.0*hh2.x) + hh2.y*60.))*(0.4 + 0.6*clamp(uvs.y/0.5, 0., 1.));
    float prof = exp(-r2/(2.0*sg*sg)) + exp(-r2/(2.0*(3.2*sg)*(3.2*sg)))*smoothstep(0.55, 0.9, mag)*0.22;
    skyCol += tint*prof*bS*sc*present*1.7*night3*alt*pol*moonW*clr;
    vec2 mw = uvs - vec2(0.5, 0.22);
    float dband = dot(mw, vec2(0.78, 0.62));
    float band = exp(-dband*dband/0.012);
    float mwI = band*(0.35 + 0.65*fbm(uvs*vec2(7., 12.) + 2.0))*(1.0 - 0.45*smoothstep(0.35, 0.7, fbm(uvs*vec2(16., 28.) + 9.0)))*0.065;
    skyCol += vec3(0.58,0.64,0.88)*mwI*night3*alt*mix(1.0, smoothstep(0.05, 0.30, mdS), illum0)*pow(clamp(1.0-uCloud, 0., 1.), 2.0);
    skyCol += vec3(0.50,0.27,0.11)*0.20*smoothstep(0.34, 0.50, uvs.y)*exp(-pow((uvs.x-0.10)/0.38, 2.0))*night3;
  }
  vec2 mp = vec2(0.2*0.5625*1.9, 0.11);
  float md = length(e-mp);
  {
    vec2 mq = (e - mp)/0.0165; float mr = length(mq);
    float illumF = 0.5*(1.0 - cos(uMoonPhase));
    float tMoon = uNight*(1.0 - uCloud*0.85);
    if(mr < 1.1){
      float zz = sqrt(max(0.0, 1.0 - mr*mr));
      vec3 nrm = vec3(mq.x, -mq.y, zz);
      vec3 Lm = vec3(sin(uMoonPhase)*cos(0.45), sin(uMoonPhase)*sin(0.45), -cos(uMoonPhase));
      float litM = smoothstep(-0.03, 0.07, dot(nrm, Lm));
      float tex = 0.74 + 0.26*smoothstep(0.30, 0.68, fbm(mq*2.4 + 3.0)) - 0.10*smoothstep(0.55, 0.85, fbm(mq*5.0 + 1.0));
      vec3 mcol = vec3(0.95,0.94,0.90)*tex*pow(max(zz, 0.0), 0.25);
      skyCol = mix(skyCol, mcol*(litM + 0.035), smoothstep(1.0, 0.93, mr)*tMoon*(0.12 + 0.88*sqrt(illumF)));
    }
    skyCol += tMoon*vec3(0.30,0.40,0.65)*0.007*illumF/(md*md*60.0 + 0.15);
  }
  float cdir = uWindX >= 0.0 ? 1.0 : -1.0;
  float cspd = 0.4 + 0.6*abs(uWindX);
  vec4 c1 = cloudLayer(e, uT, (0.006+0.010*uWind)*cdir*cspd, 2.1, clamp(uCloud*1.05,0.,1.), uCloudCol);
  vec4 c2 = cloudLayer(e+vec2(3.7,1.9), uT, (0.011+0.018*uWind)*cdir*cspd, 3.4, clamp(uCloud,0.,1.)*0.85, uCloudCol*1.04);
  skyCol = mix(skyCol, c1.rgb, c1.a*0.92*smoothstep(0.0,0.05,uCloud+0.02));
  skyCol = mix(skyCol, c2.rgb, c2.a*0.75*smoothstep(0.0,0.05,uCloud));
  vec3 sunC = mix(vec3(1.0,0.50,0.18), vec3(1.0,0.96,0.86), smoothstep(0.0, 0.55, uSunAlt));
  float cw1 = smoothstep(0.0, 0.05, uCloud + 0.02), cw2 = smoothstep(0.0, 0.05, uCloud);
  float ca = 1.0 - (1.0 - c1.a*0.92*cw1)*(1.0 - c2.a*0.75*cw2);
  vec2 sd = vec2((uvs.x - uSunPos.x)*0.5625, uvs.y - uSunPos.y);
  float sr2 = dot(sd, sd), sr = sqrt(sr2);
  float sdisc = smoothstep(0.0125, 0.0105, sr)*(0.85 + 0.15*smoothstep(0.0125, 0.0, sr));
  float sglare = 1.0/(1.0 + sr2*1400.0);
  float smie = 1.0/(1.0 + sr2*55.0);
  skyCol += sunC*uSunAmt*(sdisc*6.0*(1.0-ca) + sglare*0.32*(1.0-0.55*ca) + smie*0.10*(1.0 + 0.6*ca));
  col = mix(col, skyCol, sky);
  float farH = pow(1.0 - clamp(depth*1.6, 0.0, 1.0), 2.0)*(1.0 - sky);
  col = mix(col, mix(uSkyHor, uFogCol, 0.4)*uBright, farH*0.20*(1.0 - uNight*0.8)*(1.0 - uFog));

  // city lights and lamp
  // city at night: the photo's real windows lit in varied lamp colours, soft halos, street lamps and haze
  if(uNight > 0.15){
    float night3 = smoothstep(0.35, 0.90, uNight);
    float wmk = aux.b;
    vec2 ipx = uvs*vec2(1512., 2688.);
    vec2 wc = floor(ipx/2.5);
    float bld = hash21(floor(ipx/28.) + 7.0);
    float pOn = 0.07 + 0.40*bld*bld;
    float on = step(hash21(wc + 3.0), pOn);
    float kc = hash21(wc + 11.0);
    float inten = 0.40 + 0.60*pow(hash21(wc + 17.0), 1.6);
    vec3 wcol = kc < 0.68 ? vec3(1.0,0.72,0.36) : (kc < 0.84 ? vec3(1.0,0.52,0.20) : (kc < 0.95 ? vec3(0.92,0.96,1.0) : vec3(0.45,0.62,1.0)*(0.75 + 0.25*sin(uT*3.1 + kc*40.))));
    float flick = 0.94 + 0.06*sin(uT*(1.5 + kc*3.0) + kc*20.);
    float halo = 0.0;
    for(int i=0;i<8;i++){
      float ai = 0.785398*float(i);
      vec2 off = vec2(cos(ai), sin(ai))*(i < 4 ? 3.5 : 7.0);
      vec2 up = uvs + off/vec2(1512., 2688.);
      float onS = step(hash21(floor(up*vec2(1512., 2688.)/2.5) + 3.0), pOn);
      halo += texture(uVeg, up).b*onS*(i < 4 ? 0.7 : 0.45);
    }
    halo *= 0.125;
    float cityMask = smoothstep(0.34,0.30,uvs.x)*smoothstep(0.47,0.50,uvs.y)*smoothstep(0.66,0.60,uvs.y)*(1.0-sky);
    col += wcol*(wmk*on*flick*inten*1.20)*cityMask*night3;
    col += mix(vec3(1.0,0.68,0.32), wcol, 0.5)*halo*0.55*cityMask*night3;
    col += vec3(1.0,0.58,0.26)*0.040*cityMask*night3*(0.6 + 0.8*fbm(uvs*vec2(40.,70.)));
    for(int i=0;i<4;i++){
      vec2 lpc = vec2(0.012 + 0.025*float(i), 0.598 + 0.0032*float(i));
      vec2 dd = (uvs - lpc)*vec2(0.5625, 1.0);
      col += vec3(1.0,0.55,0.20)*night3*(0.00003/(dot(dd,dd)+0.00003) + 0.0004/(dot(dd,dd)*900.0 + 0.0004*60.0))*0.5*(1.0 - sky);
    }
  }
  // chimney smoke from the old city (winter heating) bending with the wind
  if(uSmoke > 0.02){
    float sm = 0.0;
    for(int i=0;i<4;i++){
      float fi = float(i);
      vec2 b = i == 0 ? vec2(0.060,0.548) : (i == 1 ? vec2(0.115,0.528) : (i == 2 ? vec2(0.190,0.540) : vec2(0.262,0.512)));
      float h = b.y - uvs.y;
      if(h > 0.0 && h < 0.11){
        float wd = 0.0012 + 0.055*h;
        float bend = uWindX*(0.20 + 0.80*uWind)*h*1.6;
        float wob = (fbm(vec2(h*22. - uT*0.5, fi*3.1)) - 0.5)*0.4*h;
        float dxs = (uvs.x - b.x) - bend - wob;
        float dens = exp(-dxs*dxs/(wd*wd))*smoothstep(0.0, 0.006, h)*(1.0 - smoothstep(0.04, 0.11, h));
        dens *= 0.55 + 0.90*fbm(vec2(h*55. - uT*1.2, dxs*90. + fi*7.));
        sm += dens;
      }
    }
    vec3 smokeCol = vec3(0.45,0.44,0.43)*uGrade*uBright;
    col = mix(col, smokeCol, clamp(sm*0.38*uSmoke, 0.0, 0.55)*(1.0 - sky));
  }

  // night traffic on the street at the left: moving headlights and tail lights
  if(uNight > 0.3){
    float n3c = smoothstep(0.40, 0.90, uNight);
    for(int i=0;i<2;i++){
      float fi = float(i);
      float per = 17.0 + 7.0*fi;
      float phc = fract((uT + fi*9.0)/per);
      float dirC = fi < 0.5 ? 1.0 : -1.0;
      float sC = dirC > 0.0 ? phc : 1.0 - phc;
      vec2 cp = vec2(-0.015 + 0.145*sC, 0.596 + 0.028*sC);
      float visC = smoothstep(0.0, 0.08, phc)*smoothstep(1.0, 0.92, phc);
      vec3 headC = dirC > 0.0 ? vec3(1.0,0.95,0.80) : vec3(1.0,0.12,0.10);
      for(int k=0;k<2;k++){
        vec2 dd = (uvs - cp - vec2((float(k) - 0.5)*0.0042, 0.0))*vec2(0.5625, 1.0);
        float g = 0.00002/(dot(dd,dd) + 0.00002) + 0.0005/(dot(dd*vec2(1.0,2.2), dd*vec2(1.0,2.2))*600.0 + 0.0005*40.0);
        col += headC*g*visC*n3c*(1.0 - sky)*0.55;
      }
    }
  }

  vec2 lp = vec2(0.207*0.5625, 0.797);
  vec2 dl = e - lp; dl.y *= 0.55;
  col += vec3(1.0,0.78,0.45)*uLamp*0.0006/(dot(dl,dl)+0.0007)*(1.0+0.06*sin(uT*9.))*0.75;
  vec2 dg = (e - (lp+vec2(0.0,0.10))); dg.y*=2.6;
  col += vec3(1.0,0.76,0.42)*uLamp*0.09*smoothstep(0.010,0.0,dot(dg,dg))*step(0.84,uvs.y)*(1.0-sky);

  // fog
  float fogA = uFog*mix(0.28,1.0,1.0-depth);
  fogA *= 0.78 + 0.45*fbm(vec2(uvs.x*3.0+uT*0.02, uvs.y*5.0 - uT*0.01));
  col = mix(col, uFogCol, clamp(fogA,0.,0.94));

  // flagpole drawn from the roof up (shares the roof's parallax so it stays attached)
  {
    vec2 uvp = uv + uTilt*(uPoleDepth-0.40)*uPar;
    vec2 ppx = uvp*vec2(1512., 2688.);
    float tx = ppx.x - 983.0;
    if(ppx.y > 855.0 && ppx.y < 1079.5 && tx > -1.0 && tx < 5.0){
      vec3 c0 = vec3(0.93,0.89,0.86), c1 = vec3(0.69,0.64,0.60), c2 = vec3(0.45,0.40,0.36), c3 = vec3(0.89,0.85,0.82);
      vec3 pc = tx < 1.0 ? mix(c0, c1, clamp(tx, 0., 1.)) : (tx < 2.0 ? mix(c1, c2, tx - 1.0) : (tx < 3.0 ? mix(c2, c3, tx - 2.0) : c3));
      float pa = min(smoothstep(0.0, 0.7, tx), smoothstep(4.0, 3.3, tx)) * smoothstep(859.0, 861.0, ppx.y);
      pc = mix(vec3(dot(pc,wl)), pc, 1.0-uDesat)*uGrade*uBright;
      pc = mix(pc, uFogCol, clamp(uFog*0.6, 0., 0.9));
      col = mix(col, pc, pa);
    }
    vec2 fd = ppx - vec2(985.0, 859.3);
    float ball = smoothstep(3.1, 2.2, length(fd));
    vec3 bc = mix(vec3(0.95,0.86,0.62), vec3(0.40,0.34,0.24), smoothstep(-1.5, 2.5, fd.x + fd.y))*uGrade*uBright;
    col = mix(col, bc, ball);
  }

  float shaftV = 0.0;
  // sun shafts: march toward the sun through the sky matte, so rays pass only through gaps between the structures
  if(uSunAmt > 0.02){
    vec2 dlt = uSunPos - uvs;
    vec2 stp = dlt/20.0;
    vec2 qs = uvs + stp*hash21(gl_FragCoord.xy);
    float occ = 0., ws = 0., wgt = 1.0;
    for(int i=0;i<20;i++){ occ += wgt*texture(uData, qs).g; ws += wgt; qs += stp; wgt *= 0.955; }
    occ /= ws;
    float dd = length(vec2(dlt.x*0.5625, dlt.y));
    float ang = atan(dlt.y, dlt.x*0.5625);
    vec2 av = vec2(cos(ang), sin(ang));
    float rayN = mix(0.45, 1.0, smoothstep(0.30, 0.80, vnoise(av*3.0 + vec2(uT*0.012, 3.0))))*(0.80 + 0.20*vnoise(av*11.0 + 1.7));
    float shaft = occ*rayN*exp(-dd*2.2);
    shaftV = shaft;
    float hazeS = 0.35 + 0.9*uFog + 0.5*(1.0 - uSunAlt);
    col += sunC*shaft*uSunAmt*0.22*hazeS;
  }

  // dust motes floating in the sunlight
  if(uSunAmt > 0.25 && uCloud < 0.7 && uRain < 0.1){
    float dm = 0.0;
    for(int i=0;i<3;i++){
      float fi = float(i);
      float cells = 70. + 55.*fi;
      vec2 qd = e*cells;
      qd.x -= uT*(0.012 + uWindX*0.02 + 0.01*fi)*cells;
      qd.y += uT*(0.006 - 0.004*fi)*cells;
      vec2 idd = floor(qd), fd = fract(qd);
      vec2 hd = hash22(idd + fi*13.0);
      vec2 cd = 0.5 + 0.3*vec2(sin(uT*(0.4 + hd.x) + hd.y*6.28), cos(uT*(0.35 + hd.y) + hd.x*6.28));
      float twd = 0.5 + 0.5*sin(uT*(0.8 + 2.0*hd.x) + hd.y*30.);
      dm += smoothstep(0.05 + 0.05*hd.y, 0.0, length(fd - cd))*step(hd.x, 0.07)*twd*(0.5 + 0.25*fi);
    }
    col += sunC*dm*uSunAmt*(0.25 + 1.1*shaftV)*0.75*(1.0 - 0.5*sky);
  }

  // birds: flocks that flap in bursts then glide, drifting across the sky
  if(uBirds > 0.01 && e.y < 0.46){
    float bm = 0.;
    for(int i=0;i<8;i++){
      float fi = float(i);
      float fl = fi < 3. ? 0. : (fi < 5. ? 1. : 2.);
      float kIn = fi < 3. ? fi : (fi < 5. ? fi-3. : fi-5.);
      float dirB = fl == 1. ? -1. : 1.;
      float spd = fl == 0. ? 0.048 : (fl == 1. ? 0.036 : 0.060);
      float cyc = fl == 0. ? 46. : (fl == 1. ? 61. : 53.);
      float tl = mod(uT + fl*17., cyc);
      float travel = tl*spd;
      if(travel > 0.5625 + 0.30) continue;
      float lead = travel - 0.12;
      float xf = dirB > 0. ? lead - kIn*0.020 : (0.5625 - lead) + kIn*0.020;
      float yf = (fl == 0. ? 0.17 : (fl == 1. ? 0.26 : 0.11)) + 0.018*sin(lead*8. + fl*2.) + kIn*0.008;
      float sz = (fl == 0. ? 0.0125 : (fl == 1. ? 0.0095 : 0.0145)) * (0.92 + 0.16*hash11(fi*3.7));
      float fr = 3.4 + 0.5*hash11(fi*7.1);
      float cy2 = mod(uT/8. + fl*0.31, 1.0);
      float flapAmt = smoothstep(0.0, 0.06, cy2) * smoothstep(0.62, 0.55, cy2);
      float ph = 6.2831853*fr*uT + kIn*0.7 + hash11(fi)*2.;
      float yb2 = yf + 0.0012*flapAmt*sin(ph + 1.6);
      vec2 q = (e - vec2(xf, yb2))/sz;
      bm = max(bm, birdShape(q, ph, flapAmt));
    }
    col = mix(col, vec3(0.07,0.065,0.065)*uGrade*uBright*1.5, bm*uBirds*0.88);
  }

  // pedestrians: each slot draws a fresh random plan per cycle (direction, speed, a pause to look around);
  // a couple walks together; one person lingers and takes a few steps; umbrellas open with rain or snow
  if(uPeople > 0.01 && uvs.y > 0.84 && uvs.x < 0.46){
    for(int j=0;j<5;j++){
      float fj = float(j);
      float fk = (j == 3) ? 2.0 : fj;
      float Tj = j == 0 ? 26. : (j == 1 ? 31. : (j == 4 ? 23. : 37.));
      float tt = uT + fk*11.3 + 4.0;
      float cyc = floor(tt/Tj);
      float r = tt - cyc*Tj;
      float s1 = hash11(cyc*7.31 + fk*19.7);
      float s2 = hash11(cyc*3.17 + fk*8.9 + 2.0);
      float s3 = hash11(cyc*5.53 + fk*4.1 + 5.0);
      float yb = 0.885 + 0.095*s2;
      if(j == 3) yb += 0.010;
      float hg = 0.026 + (yb-0.85)*0.075;
      float stride = hg*0.82;
      float spd = stride*(0.85 + 0.30*s3)*((j == 2 || j == 3) ? 0.82 : 1.0);
      float xmax = 0.5625*(0.11 + clamp((yb-0.822)/0.078, 0., 1.)*0.327) - 0.015;
      float dirS = s1 > 0.5 ? 1.0 : -1.0;
      float xx, dist, dir = dirS, amp = 1.0, vis = 1.0;
      if(j == 4){
        float pairI = floor(cyc*0.5);
        float L4 = 0.03 + 0.05*hash11(pairI*2.7 + 5.);
        float par = mod(cyc, 2.0);
        float tw4 = L4/spd;
        float prog = clamp(r/tw4, 0., 1.);
        float b4 = 0.13 + 0.02*hash11(pairI);
        xx = par < 0.5 ? b4 + L4*prog : b4 + L4*(1.0 - prog);
        dir = par < 0.5 ? 1.0 : -1.0;
        dist = pairI*2.0*L4 + (par < 0.5 ? L4*prog : L4 + L4*prog);
        amp = r < tw4 ? smoothstep(0., 0.3, r)*(1.0 - smoothstep(tw4 - 0.3, tw4, r)) : 0.0;
        yb = 0.935; hg = 0.0305; stride = hg*0.82;
      } else {
        float x0 = dirS > 0. ? -0.03 : xmax + 0.02;
        float Lp = xmax + 0.05;
        float pz = s3 > 0.55 ? 2.0 + 3.0*s2 : 0.0;
        float tw = Lp/spd;
        float tm = tw*(0.35 + 0.30*s1);
        float walked = r < tm ? r*spd : (r < tm + pz ? tm*spd : (r - pz)*spd);
        float lifeT = tw + pz;
        vis = r < lifeT ? smoothstep(0., 0.7, min(r, lifeT - r)) : 0.0;
        bool paused = (r >= tm && r < tm + pz);
        amp = paused ? 0.0 : smoothstep(0., 0.4, min(r, lifeT - r));
        xx = x0 + dirS*min(walked, Lp);
        if(j == 3) xx -= dirS*0.032;
        dist = walked;
        if(vis < 0.01) continue;
      }
      vec2 c0 = vec2(xx, yb);

      float shd = smoothstep(1.0, 0.0, length((e - (c0 + vec2(hg*0.50, hg*0.03)))/vec2(hg*0.62, hg*0.08)));
      col *= 1.0 - shd*0.36*uShadow*vis;

      vec2 q = (e - c0)/hg; q.x *= dir;
      if(abs(q.x) > 0.8 || q.y < -1.32 || q.y > 0.35) continue;
      float phi = 6.2831853*dist/stride;
      float bob = 0.012*cos(2.0*phi)*amp + 0.003*sin(uT*1.3 + fj)*(1.0 - amp);
      float look = 0.012*sin(uT*0.7 + fj*2.0)*(1.0 - amp);
      vec2 hip = vec2(0.0, -0.50 + bob);
      vec2 sh = vec2(0.03*amp, -0.80 + bob);
      float umb = smoothstep(0.10 + 0.30*hash11(fk*3.3 + cyc*1.7), 0.20 + 0.30*hash11(fk*3.3 + cyc*1.7), uPrecip);
      float legs = 1e3, arms = 1e3;
      for(int i=0;i<2;i++){
        float phL = phi + float(i)*3.14159265;
        float th = 0.50*sin(phL)*amp;
        float kf = 0.80*max(0.0, cos(phL))*amp + 0.04;
        vec2 knee = hip + 0.25*vec2(sin(th), cos(th));
        vec2 ank = knee + 0.25*vec2(sin(th - kf), cos(th - kf));
        legs = min(legs, min(sdSeg(q, hip, knee) - 0.050, min(sdSeg(q, knee, ank) - 0.040, sdSeg(q, ank, ank + vec2(0.055, 0.0)) - 0.028)));
        float aa = -0.40*sin(phL)*amp;
        vec2 el = sh + 0.17*vec2(sin(aa), cos(aa));
        vec2 hd = el + 0.15*vec2(sin(aa + 0.30*amp), cos(aa + 0.30*amp));
        float armFree = min(sdSeg(q, sh, el) - 0.033, sdSeg(q, el, hd) - 0.027);
        float armUp = min(sdSeg(q, sh, vec2(0.08, -0.84)) - 0.033, sdSeg(q, vec2(0.08, -0.84), vec2(0.10, -0.96)) - 0.027);
        arms = min(arms, (i == 0 && umb > 0.5) ? armUp : armFree);
      }
      float torso = sdSeg(q, hip + vec2(0.0, 0.02), sh) - 0.088;
      float head = length(q - (sh + vec2(0.012 + look, -0.115))) - 0.075;
      float fw = fwidth(q.x)*1.1;
      float ch = hash11(fk*9.1 + cyc*2.3);
      vec3 jacket = ch < 0.2 ? vec3(0.13,0.17,0.26) : (ch < 0.4 ? vec3(0.36,0.20,0.15) : (ch < 0.6 ? vec3(0.21,0.23,0.18) : (ch < 0.8 ? vec3(0.45,0.42,0.38) : vec3(0.30,0.12,0.14))));
      vec3 pants = vec3(0.09,0.10,0.14);
      vec3 skin = vec3(0.34,0.25,0.20);
      vec3 illum = mix(vec3(0.50,0.40,0.31), vec3(1.13,1.01,0.82), 0.62);
      vec3 pc = vec3(0.0); float pa = 0.0;
      float aLeg = smoothstep(fw, -fw, legs); pc = mix(pc, pants, aLeg); pa = max(pa, aLeg);
      float aTor = smoothstep(fw, -fw, min(torso, arms)); pc = mix(pc, jacket, aTor); pa = max(pa, aTor);
      float aHd = smoothstep(fw, -fw, head); pc = mix(pc, skin*0.8, aHd); pa = max(pa, aHd);
      if(umb > 0.01){
        float ci = hash11(fk*5.7 + cyc*1.3)*7.0;
        vec3 uc = ci < 1. ? vec3(0.78,0.10,0.12) : (ci < 2. ? vec3(0.10,0.28,0.72) : (ci < 3. ? vec3(0.90,0.72,0.10) : (ci < 4. ? vec3(0.10,0.52,0.26) : (ci < 5. ? vec3(0.48,0.18,0.58) : (ci < 6. ? vec3(0.08,0.08,0.10) : vec3(0.08,0.55,0.62))))));
        vec2 dd = vec2((q.x - 0.10)/0.42, (q.y + 1.06)/0.17);
        float can = dd.y < 0.0 ? (length(dd) - 1.0)*0.17 : 1e3;
        float handle = sdSeg(q, vec2(0.10, -0.96), vec2(0.10, -1.07)) - 0.011;
        float aCan = smoothstep(fw, -fw, can)*umb;
        float aHan = smoothstep(fw, -fw, handle)*umb;
        vec3 cc = uc*(0.86 + 0.14*step(0.5, fract(dd.x*2.5 + 0.25)))*(0.80 + 0.20*(1.0 - length(dd)));
        pc = mix(pc, vec3(0.10,0.09,0.09), aHan); pa = max(pa, aHan);
        pc = mix(pc, cc, aCan); pa = max(pa, aCan);
      }
      col = mix(col, pc*illum*uGrade*uBright, pa*uPeople*0.95*vis);
    }
  }

  // precipitation (screen space, three depth layers each)
  float rn = 0., sn = 0.;
  float wl2 = uWindX*(0.75 + 0.5*uGust);
  if(uRain > 0.01){
    float dn = 0.55 + 0.45*uRain;
    float sl = clamp(wl2*(0.10 + 0.90*uWind), -0.9, 0.9);
    rn += rainLayer(e, uT, 120., 0.95, sl, 0.50*dn, 1.0)*0.30;
    rn += rainLayer(e, uT,  82., 1.40, sl, 0.42*dn, 2.0)*0.42;
    rn += rainLayer(e, uT,  52., 1.95, sl, 0.34*dn, 3.0)*0.58;
    col = mix(col, vec3(0.80,0.86,0.96)*(0.50+0.50*(1.0-uNight)), clamp(rn*uRain,0.,0.80));
  }
  if(uSnow > 0.01){
    float dn = 0.30 + 0.70*uSnow;
    float wv = wl2*(0.05 + 0.40*uWind);
    sn += snowLayer(e, uT, 190., 0.040, wv*0.6, 0.20*dn, 1.0, 0.30, 0.00)*0.45;
    sn += snowLayer(e, uT, 120., 0.065, wv*0.8, 0.20*dn, 2.0, 0.30, 0.45)*0.62;
    sn += snowLayer(e, uT,  75., 0.100, wv*1.0, 0.18*dn, 3.0, 0.40, 0.90)*0.82;
    sn += snowLayer(e, uT,  42., 0.160, wv*1.2, 0.14*dn, 4.0, 0.55, 1.35)*0.95;
    sn += snowLayer(e, uT,  24., 0.240, wv*1.4, 0.07*dn, 5.0, 0.80, 1.80)*0.75;
    col = mix(col, vec3(0.96,0.97,1.0)*(0.55+0.45*(1.0-uNight)), clamp(sn*uSnow,0.,0.95));
  }

  if(uBoltOn > 0.5 && uvs.y < 0.46){
    float by = uvs.y;
    float jag = (fbm(vec2(by*16.0, uBoltX*9.0)) - 0.5)*0.10 + (fbm(vec2(by*47.0, uBoltX*5.0)) - 0.5)*0.03;
    float dxb = (uvs.x - uBoltX - jag)*0.5625;
    float boltI = exp(-abs(dxb)*520.0) + 0.25*exp(-abs(dxb)*90.0);
    col += vec3(0.85,0.90,1.0)*boltI*uFlash*(1.0 - smoothstep(0.30, 0.46, by))*1.2;
  }
  col += uFlash*vec3(0.62,0.68,0.95)*(0.35+0.65*sky);
  col *= 1.0 - 0.18*smoothstep(0.55, 1.1, length((p-0.5)*vec2(1.0,0.75))*1.5);
  col += (hash21(gl_FragCoord.xy + fract(uT)*173.0) - 0.5)*0.010;
  o = vec4(col, 1.0);
}