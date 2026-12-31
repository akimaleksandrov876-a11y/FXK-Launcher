in vec2 uv;
in vec3 p;
in vec4 paint;
flat in int shape;
out vec4 result;
uniform mat4 Transform;
uniform vec4 Params; // time, strength, wind, mode
uniform vec2 Origin;
uniform vec3 Sky;
uniform sampler2D Scene;
uniform sampler2D Depth;
uniform bool Reflections;

float hash(vec2 v) {
    vec3 a=fract(vec3(v.xyx)*vec3(0.1031,0.0937,0.0973));
    a+=dot(a,a.yzx+33.33);
    return fract((a.x+a.y)*a.z);
}
float noise(vec2 v) {
    vec2 i=floor(v),f=fract(v);
    f=f*f*(3.0-2.0*f);
    return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),mix(hash(i+vec2(0,1)),hash(i+1.0),f.x),f.y);
}
float clouds(vec2 v) {
    mat2 r=mat2(1.66,-1.23,1.23,1.66);
    float c=0.55*noise(v);
    v=r*v+5.6; c+=0.26*noise(v);
    v=r*v; c+=0.13*noise(v);
    return c+0.06*noise(r*v);
}
vec3 mirror(vec3 ray, vec3 fallback) {
    // Project a ray into a copy of the current scene. Leave off-screen samples to the sky.
    vec4 q=Transform*vec4(p,1.0),d=Transform*vec4(ray,0.0);
    float t=0.13;
    for(int i=0;i<15;i++) {
        t=t*1.29+0.09;
        vec4 a=q+t*d;
        vec3 s=a.xyz/a.w*0.5+0.5;
        if(a.w<=0.0||any(lessThan(s.xy,vec2(0.002)))||any(greaterThan(s.xy,vec2(0.998)))) break;
        float diff=(s.z-texture(Depth,s.xy).r)*a.w*a.w;
        if(diff>=0.0 && diff<0.014+0.019*t) {
            vec2 edge=min(s.xy,1.0-s.xy);
            return mix(fallback,texture(Scene,s.xy).rgb,smoothstep(0.0,0.065,min(edge.x,edge.y)));
        }
    }
    return fallback;
}
float line(float d,float w) { return 1.0-smoothstep(0.0,w,abs(d)); }
void main() {
    vec4 c=paint;
    float r=length(uv);
    float t=Params.x;
    if(shape==1) c.a*=max(0.0,exp(-4.8*r*r)-0.009);
    if(shape==2) c.a*=line(uv.x,1.0);
    if(shape==3) {
        float angle=atan(uv.y,uv.x);
        float arm=abs(sin(3.0*angle))*r;
        float twig=line(arm-abs(r-0.44)*1.5,0.13)*(1.0-smoothstep(0.55,0.7,r));
        c.a*=max(max(line(arm,0.20),twig),line(r,0.45))*(1.0-smoothstep(0.72,0.97,r));
    }
    if(shape==4 || shape==12) {
        float d=abs(uv.x+0.10*uv.y)-(1.0-uv.y*uv.y)*(shape==4?0.54:0.68);
        if(shape==4) d+=0.06*cos(uv.y*20.0);
        c.a*=1.0-smoothstep(-0.10,0.06,d);
        c.rgb*=0.87+0.16*uv.x+0.16*line(uv.x,0.08);
    }
    if(shape==5) c.a*=(line(r-0.84,0.13)+0.42*line(r-0.54,0.07));
    if(shape==6) {
        vec2 s=abs(uv);
        c.a*=max(line(pow(s.x,0.52)+pow(s.y,0.52),1.05)*2.2,exp(-12.0*r*r));
    }
    if(shape==7) {
        vec2 w=Origin+p.xz;
        float n=noise(w*0.73)*0.62+noise(w*1.81)*0.27+noise(w*5.32)*0.11;
        float level=0.40+Params.y*0.22;
        float pool=1.0-smoothstep(level-0.024,level+0.008,n);
        float facing=clamp(-normalize(p).y,0.0,1.0);
        float glint=0.16+pow(1.0-facing,3.0)*0.78;
        vec3 water=Sky*vec3(0.70,0.82,0.94);
        if(Reflections && pool>0.001) {
            vec2 ripple=vec2(sin(w.y*43.0-t*3.4),cos(w.x*38.0+t*2.1));
            vec3 ray=reflect(normalize(p),normalize(vec3(ripple.x*0.008,1.0,ripple.y*0.011)));
            vec3 scenery=mirror(ray,water);
            water=mix(water,scenery,0.88);
            glint+=0.17;
        }
        float edge=line(n-level,0.014);
        c.rgb=mix(vec3(0.018,0.038,0.057),water,pool*(0.64+glint*0.36))+edge*0.12;
        c.a*=0.12+pool*(0.22+glint*0.54)+0.11*edge;
    }
    if(shape==8) {
        vec2 w=Origin+p.xz;
        float n=noise(w*1.55)*0.54+noise(w*6.4)*0.25+hash(floor(w*24.0))*0.21;
        c.a*=smoothstep(0.67-Params.y*0.75,0.85-Params.y*0.60,n);
        c.rgb*=0.86+n*0.23;
    }
    if(shape==9) {
        float d=length(uv*vec2(1.1,0.98));
        c.a*=(1.0-smoothstep(0.64,1.0,d))*(0.72+0.28*sin(uv.y*18.0));
        c.rgb+=line(d-0.72,0.12)*0.34;
    }
    if(shape==10) {
        vec3 dir=normalize(p);
        float h=max(dir.y,0.0);
        vec2 q=dir.xz/(0.15+h)*1.28+vec2(t*(0.008+Params.z*0.032),0.013*t);
        float n=clouds(q)+0.23*clouds(q*3.45+vec2(t*0.016,5.0));
        float light=smoothstep(0.0,0.52,h);
        vec3 horizon=Sky;
        if(Params.w>4.5) horizon=mix(vec3(0.94,0.255,0.10),Sky,smoothstep(0.0,0.22,h));
        c.rgb=mix(horizon,c.rgb*(0.42+0.96*n)+0.16*line(n-0.83,0.30),light);
    }
    if(shape==11) c.a*=1.0-smoothstep(0.14,0.88,r);
    if(shape==13) {
        c.a*=1.0-smoothstep(0.78,1.0,abs(uv.y));
        c.rgb+=0.32*line(uv.y,0.16)+0.22*line(abs(uv.y)-0.67,0.17);
    }
    if(shape==14) {
        float d=abs(uv.x*1.55+uv.y*0.22)+abs(uv.y*1.18-0.18);
        c.a*=1.0-smoothstep(0.83,0.94,d);
        c.rgb*=0.68+0.38*step(0.0,uv.x)+0.18*step(0.0,uv.y);
    }
    result=c;
}
