// centre lines of a skeleton: round ends and joins, antialiased edges
uniform vec4 colorMesh;
uniform int useColors;
uniform float thickness;
uniform float antialias;

uniform int clipactive;
uniform vec3 clipmin;
uniform vec3 clipmax;
uniform mat4 cliptransform;

uniform int wOIT;
uniform float depthDecay;
uniform float fnratio;

in vec2 vLocal;
flat in float vLen;
flat in vec4 vC0;
flat in vec4 vC1;
flat in vec3 vP0;
flat in vec3 vP1;

out vec4 fragColor;

float linearizeDepth(float z)
{
	return z/(z - fnratio*z + fnratio);
}

void main()
{
	float f = vLen > 1e-4 ? clamp( vLocal.x / vLen, 0.0, 1.0 ) : 0.0;
	
	if(clipactive > 0)
	{
		vec3 posclip = ( cliptransform * vec4( mix( vP0, vP1, f ), 1.0 ) ).xyz;
		vec3 s = step( clipmin, posclip ) - step( clipmax, posclip );
		if(s.x * s.y * s.z == clipactive - 1)
		{
			discard;
		}
	}
	
	// distance (pixels) to the segment
	float dist;
	if(vLocal.x < 0.0)
	{
		dist = length( vLocal );
	}
	else if(vLocal.x > vLen)
	{
		dist = length( vLocal - vec2( vLen, 0.0 ) );
	}
	else
	{
		dist = abs( vLocal.y );
	}
	float cover = clamp( ( 0.5 * thickness - dist ) / antialias + 0.5, 0.0, 1.0 );
	if(cover <= 0.0)
	{
		discard;
	}
	
	// push pixels away from the centre line slightly back, so where segments overlap
	// (joins) the one closer to its centre line wins: round joins, 
	// and the soft (antialiased) edge of one segment does not hide the next one
	float halfw = 0.5 * thickness + antialias;
	gl_FragDepth = gl_FragCoord.z + ( dist / halfw ) * ( 4e-7 + 2.0 * halfw * fwidth( gl_FragCoord.z ) );
	
	vec4 colorout = colorMesh;
	if(useColors > 0)
	{
		vec4 c = mix( vC0, vC1, f );
		colorout = vec4( c.rgb, c.a * colorMesh.a );
	}
	colorout.a = colorout.a * cover;
	
	if(wOIT > 0)
	{
		float z = linearizeDepth( gl_FragCoord.z );
		float weight = exp( - depthDecay * z );
		colorout.xyz = colorout.xyz * colorout.a * weight;
		colorout.a = colorout.a * weight;
	}
	fragColor = colorout;
}
