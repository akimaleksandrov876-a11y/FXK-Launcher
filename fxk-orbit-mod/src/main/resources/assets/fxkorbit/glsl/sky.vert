out vec3 ray;
out vec2 screenUV;
uniform mat4 Inverse;
void main(){
    vec2 v=vec2(gl_VertexID==1?3.0:-1.0,gl_VertexID==2?3.0:-1.0);
    gl_Position=vec4(v,1.0,1.0);
    screenUV=v*0.5+0.5;
    ray=(Inverse*gl_Position).xyz;
}
