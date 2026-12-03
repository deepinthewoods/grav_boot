#ifdef GL_ES
precision mediump float;
#endif

//fixed number of lights
#define N_LIGHTS 4
#define N_LAYERS 7

//attributes from vertex shader
varying vec4 vColor;
// TODO: Test highp atlas UVs on a mediump GLES device before changing this varying.
varying vec2 vTexCoord;

//our texture samplers
uniform sampler2D u_texture;   //diffuse map
//uniform sampler2D u_normals;   //normal map
uniform sampler2D u_index_texture;
//values used for shading algorithm...
#ifdef GL_FRAGMENT_PRECISION_HIGH
#define LIGHT_PRECISION highp
#else
#define LIGHT_PRECISION
#endif
uniform LIGHT_PRECISION vec2 InvResolution;
uniform float Aspect;
uniform LIGHT_PRECISION vec3 LightPos[N_LIGHTS];
uniform vec4 LayerLight[N_LAYERS * N_LIGHTS]; // falloff.xyz and height offset
uniform int ActiveLights;
uniform float Zoom;
//Flat shading in four steps
#define STEP_A 0.2
#define STEP_B 0.55
#define STEP_C 1.0
#define STEP_D 1.4
const float INDEXPIXELHEIGHT = 1.5 / 66.0;
const float NORMAL_PIXEL_HEIGHT = 0.5 / 66.0;
const float RAMP_PIXEL_HEIGHT = 4.5 / 66.0;

void main() {
	//RGBA of our diffuse color
	vec4 DiffuseColor = texture2D(u_texture, vTexCoord);
	#ifdef IMMEDIATE
	//DiffuseColor *= 0.0000001;
	//DiffuseColor += vec4(1., 1., 1., 1.);
	//DiffuseColor.r = 0.1f;
	#endif
	//RGB of our normal map
	//vec3 NormalMap = texture2D(u_index_texture, vTexCoord).rgb;
	vec4 IndexedColor = texture2D(u_index_texture, vec2(DiffuseColor.r , INDEXPIXELHEIGHT));
	vec3 NormalMap = texture2D(u_index_texture, vec2(DiffuseColor.g, NORMAL_PIXEL_HEIGHT)).rgb;
	vec3 N = normalize(NormalMap * 2.0 - 1.0);
	LIGHT_PRECISION vec2 screenPos = gl_FragCoord.xy * InvResolution;
	float Sum = 0.0;
   // float layerIndex = float(int(DiffuseColor.b * 128.0));
    float layerIndex = 0.;;
    #ifdef IMMEDIATE
    layerIndex = float(int(vColor.r * 128.0));
    //layerIndex = 2.;
    #else
    layerIndex = float(int(DiffuseColor.b * 128.0));

    #endif
	for (int layer = 0; layer < N_LAYERS; layer++) {
		if (float(layer) == layerIndex) {

			for (int i = 0; i < N_LIGHTS; i++) {
				if (i >= ActiveLights) break;
				vec4 data = LayerLight[layer * N_LIGHTS + i];
				LIGHT_PRECISION vec3 LightDir = LightPos[i] - vec3(screenPos, 0.0);
				LightDir.z += data.w;
				LightDir.x *= Aspect;
				LIGHT_PRECISION float len = length(LightDir);
				float D = len * Zoom;
				float Attenuation = 1.0 / (data.x + data.y * D + data.z * D * D);
				vec3 L = len > 0.0 ? LightDir / len : vec3(0.0);
				Attenuation *= max(dot(N, L), 0.0);
				Sum = max(Sum, Attenuation);
			}
		}
	}
    Sum = texture2D(u_index_texture, vec2(Sum , RAMP_PIXEL_HEIGHT)).r;

	//Here is where we apply some toon shading to the light
	//Sum = 1.0;

	gl_FragColor = vec4(IndexedColor.rgb * Sum, IndexedColor.a);
}
