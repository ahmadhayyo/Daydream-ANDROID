#version 300 es
in vec2 aUV;
uniform vec2 uRes, uScale, uShift, uImg, uHoist, uSize, uCenter;
uniform float uT, uWind, uGust, uDirX;
out vec2 vUV; out vec3 vN;
float h21(vec2 p){ vec3 p3 = fract(vec3(p.xyx)*.1031); p3 += dot(p3, p3.yzx+33.33); return fract((p3.x+p3.y)*p3.z); }
float vn(vec2 p){ vec2 i=floor(p), f=fract(p); f=f*f*(3.-2.*f);
  return mix(mix(h21(i),h21(i+vec2(1,0)),f.x), mix(h21(i+vec2(0,1)),h21(i+vec2(1,1)),f.x), f.y); }
void main(){
  float u = aUV.x, v = aUV.y;
  float W = clamp(uWind*(0.55 + 0.90*uGust), 0.0, 1.25);
  float ws = clamp(W*1.5, 0., 1.);
  float A = smoothstep(0.0, 0.14, u)*pow(u, 1.05);
  float amp = 0.05 + 0.42*W;
  float w1 = 3.8 + 9.5*W, k1 = 5.0 + 3.6*W;
  float w2 = w1*(1.52 + 0.08*sin(uT*0.31)), k2 = k1*1.75;
  float w3 = w1*2.35, k3 = k1*2.9;
  float p1 = k1*u - w1*uT + 1.25*v;
  float p2 = k2*u - w2*uT - 0.85*v + 1.9;
  float p3 = k3*u - w3*uT + 2.2*v + 4.1;
  float z   = amp*A*(sin(p1) + 0.55*sin(p2) + 0.26*sin(p3))*0.72;
  float dzu = amp*A*(k1*cos(p1) + 0.55*k2*cos(p2) + 0.26*k3*cos(p3))*0.72;
  float dzv = amp*A*(1.25*cos(p1) - 0.4675*cos(p2) + 0.572*cos(p3))*0.72;
  float fl = (vn(vec2(u*6.0 - uT*(2.2 + 4.0*W), v*2.5 + uT*0.7)) - 0.5)*2.0;
  float fa = pow(u, 2.4)*(0.02 + 0.22*W);
  z += fl*fa; dzv += fl*fa*0.6;
  float len = uSize.x*(0.20 + 0.80*ws)*(1.0 - 0.06*abs(z)*3.0);
  float x = u*len*uDirX;
  float droop = pow(u, 1.5)*uSize.y*0.30*(1.0 - ws);
  float y = v*uSize.y + z*uSize.y*0.24 + droop + u*u*uSize.y*0.03*(1.0 - 0.4*ws) + fl*fa*uSize.y*0.10;
  float th = 0.06*sin(uT*0.23 + 0.5) + 0.05*sin(uT*0.61 + 1.3) + 0.10*(uGust - 0.5)*W;
  vec2 loc = vec2(cos(th)*x - sin(th)*y, sin(th)*x + cos(th)*y);
  vec2 P = uHoist + loc;
  vec2 uvImg = P/uImg;
  vec2 pr = (uvImg - uShift - uCenter)/(uScale*0.90) + 0.5;
  gl_Position = vec4(pr.x*2.0 - 1.0, 1.0 - pr.y*2.0, 0.0, 1.0);
  vN = normalize(vec3(-dzu*0.20, -dzv*0.20, 1.0));
  vUV = aUV;
}