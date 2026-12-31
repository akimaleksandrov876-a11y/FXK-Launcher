in vec3 ray;
in vec2 screenUV;
out vec4 frag;
uniform int Pass;
uniform int Mode;
uniform vec4 Params;
uniform float Brightness;
uniform sampler2D Image;

float hash(vec2 p){
    vec3 a=fract(p.xyx*vec3(0.1031,0.1030,0.0973));
    a+=dot(a,a.yzx+33.33);
    return fract((a.x+a.y)*a.z);
}
float noise(vec2 p){
    vec2 i=floor(p),f=fract(p);f=f*f*(3.0-2.0*f);
    return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),mix(hash(i+vec2(0,1)),hash(i+1.0),f.x),f.y);
}
float fBm(vec2 p){
    mat2 r=mat2(1.79,-1.12,1.12,1.79);
    float v=noise(p)*0.55;
    p=r*p;v+=0.28*noise(p);
    p=r*p;v+=0.12*noise(p);
    return v+0.05*noise(r*p);
}
float stars(vec2 p,float t,float threshold){
    vec2 i=floor(p);float n=hash(i);
    vec2 q=fract(p)-0.19-0.62*vec2(hash(i+7.0),hash(i-9.0));
    float r=dot(q,q);
    float twinkle=0.74+0.26*cos(n*710.0+t*1.4);
    return step(threshold,n)*twinkle*(1.24*exp(-455.0*r)+0.18*exp(-45.0*r));
}
float lineSegment(vec2 p,vec2 s,vec2 e){
    vec2 v=e-s;
    float k=clamp(dot(p-s,v)/dot(v,v),0.0,1.0);
    vec2 d=p-s-k*v;float r=dot(d,d);
    return (1.0-k)*(exp(-360000.0*r)+0.36*exp(-17500.0*r));
}
vec3 aurora(vec3 d,float t){
    vec3 col=vec3(0.0);
    for(int i=0;i<3;i++){
        float k=float(i);
        float arc=dot(d.xz,vec2(2.3,-1.14))+0.47*k+0.057*t;
        float top=0.34+0.10*k+0.08*cos(arc*4.0)+0.034*sin(arc*8.0-t*0.14)+0.052*noise(vec2(arc*6.0,t*0.12));
        float h=d.y-top;
        float rays=0.41+0.59*noise(vec2(arc*58.0+1.1*t,k+0.2*t));
        float light=exp(-abs(h)*(h<0.0?54.0:9.2))*rays;
        col+=mix(vec3(0.025,0.92,0.64),vec3(0.40,0.24,0.97),clamp(k*0.31+h*4.0,0.0,1.0))*light*0.76;
    }
    return col;
}
void main(){
    vec3 d=normalize(ray);float t=Params.x;
    if(Mode==-1){
        vec2 uv=vec2(0.5+atan(-d.x,-d.z)*0.15915494,0.5-asin(clamp(d.y,-1.0,1.0))*0.31830989);
        frag=vec4(texture(Image,uv).rgb*Brightness,1.0);return;
    }
    float h=clamp(d.y,0.0,1.0),mask=smoothstep(-0.08,0.08,d.y);
    vec2 v=d.xz/(1.0+h);
    float night=Mode==0?Params.y:1.0;
    vec3 day=mix(vec3(0.99,0.83,0.67),vec3(0.12,0.48,0.94),smoothstep(0.0,0.9,h));
    vec3 col=day;
    float opacity=0.48;
    if(Mode==0 || Mode==2 || Mode==4 || Mode==6){
        vec3 deep;
        if(Pass==2)deep=texture(Image,screenUV).rgb;
        else{
            deep=mix(vec3(0.18,0.23,0.43),vec3(0.008,0.014,0.075),pow(h,0.48));
            vec2 q=v+vec2(0.0009*t,0.0);
            float n=fBm(q*4.6+vec2(fBm(q*3.2),1.12));
            float stripe=exp(-3.7*abs(d.y-0.36+0.36*d.x-0.24*d.z+n*0.19));
            deep+=mix(vec3(0.03,0.20,0.42),vec3(0.53,0.09,0.61),smoothstep(0.31,0.68,n))*stripe*pow(n,1.45)*(Mode==6?2.1:0.76);
            if(Mode==4)deep+=aurora(d,t);
            if(Pass==1){frag=vec4(deep,1.0);return;}
        }
        float glitter=stars(v*93.0,t,0.86)+stars(v*36.0,t,0.95);
        deep+=vec3(0.81,0.93,1.0)*glitter;
        if(Params.z>0.5){
            float cycle=t*0.38;
            vec2 head=vec2(hash(vec2(floor(cycle),3.0))*1.4-0.7,0.16)+vec2(-0.83,0.79)*fract(cycle);
            deep+=vec3(0.59,0.81,1.0)*lineSegment(v,head,head+vec2(0.16,-0.18))*sin(fract(cycle)*3.14159);
        }
        col=mix(day,deep,night);opacity=mix(0.25,0.97,night);
    }else if(Mode==3){
        float n=fBm(d.xz*2.6/(0.13+h)+vec2(t*0.016,0.0));
        float flash=Params.w*smoothstep(0.93,0.99,noise(vec2(2.1,t*2.8)));
        float branch=abs(d.x+0.23+0.14*d.y+0.095*(noise(vec2(d.y*57.0,floor(t)))-0.5));
        col=mix(vec3(0.032,0.044,0.12),vec3(0.44,0.53,0.67),n*n)+flash*(0.29+exp(-290.0*branch));opacity=0.92;
    }else if(Mode==5){
        vec3 sun=normalize(vec3(0.33,0.46,1.0));float dist=length(sun-d);
        float ring=abs(dist-0.143);
        col=mix(vec3(0.88,0.21,0.11),vec3(0.064,0.018,0.094),smoothstep(0.0,0.57,h));
        float corona=0.50+0.60*fBm((d.xy-sun.xy)*16.0+t*0.05);
        col+=vec3(1.0,0.22,0.068)*exp(-8.7*ring)*corona;
        col=mix(vec3(0.023,0.006,0.038),col,smoothstep(0.14,0.144,dist));
        col+=vec3(1.0,0.72,0.41)*exp(-223.0*ring);opacity=1.0;
    }else if(Mode==7){
        float mist=fBm(d.xz*3.1/(0.23+h)+vec2(t*0.028,0.0));
        col=mix(vec3(1.0,0.52,0.68),vec3(0.37,0.22,0.63),smoothstep(0.0,0.97,h))+vec3(0.41,0.39,0.31)*mist;
        col+=stars(v*19.0+vec2(t*0.31,t*0.11),t,0.90);opacity=0.88;
    }
    frag=vec4(col*Brightness,opacity*mask);
}
