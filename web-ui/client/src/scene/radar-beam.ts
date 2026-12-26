import * as THREE from 'three';

/** The radar sees this far, in arena units. */
const RANGE = 1200;
const SEGMENTS = 64;

export type BeamMaterial = THREE.ShaderMaterial;

/** Around the cone and out along it, which the shader turns into places. */
export function createBeamShape() {
  const points: number[] = [];
  const triangles: number[] = [];
  for (let i = 0; i <= SEGMENTS; i++) {
    const around = i / SEGMENTS * 2 * Math.PI;
    points.push(around, 0, 0, around, 1, 0);
    if (i < SEGMENTS) triangles.push(2 * i, 2 * i + 1, 2 * i + 3);
  }
  const shape = new THREE.BufferGeometry();
  shape.setAttribute('position', new THREE.Float32BufferAttribute(points, 3));
  shape.setIndex(triangles);
  return shape;
}

/**
 * The radar beam is a cone from the dish, as wide as the angle the radar swept in the turn. Seen from above it covers
 * exactly the sector that was scanned. It is strongest where the dish points now and fades behind it, outwards, at the
 * floor and at the walls.
 */
export const createBeamMaterial = (halfWidth: number, halfHeight: number): BeamMaterial => new THREE.ShaderMaterial({
  transparent: true,
  depthWrite: false,
  side: THREE.DoubleSide,
  uniforms: {
    uHalfSweep: {value: 0},
    uColor: {value: new THREE.Color()},
    uArena: {value: new THREE.Vector2(halfWidth, halfHeight)},
  },
  vertexShader: `
    uniform float uHalfSweep;
    varying vec3 vWorld, vNormalWorld;
    varying float vOut, vLead;
    const float SPREAD = .046, TILT = -.014;
    vec3 ray(float around) {
      float a = abs(uHalfSweep) * cos(around), b = TILT + SPREAD * sin(around);
      return vec3(cos(b) * cos(a), sin(b), -cos(b) * sin(a));
    }
    void main() {
      float around = position.x;
      vec3 d = ray(around);
      vNormalWorld = normalize(mat3(modelMatrix) * cross(d, ray(around + .01) - ray(around - .01)));
      vOut = position.y;
      vLead = .5 + .5 * cos(around) * (uHalfSweep < 0. ? -1. : 1.);
      vec4 world = modelMatrix * vec4(d * ${RANGE}. * position.y, 1.);
      vWorld = world.xyz;
      gl_Position = projectionMatrix * viewMatrix * world;
    }`,
  fragmentShader: `
    uniform vec3 uColor;
    uniform vec2 uArena;
    varying vec3 vWorld, vNormalWorld;
    varying float vOut, vLead;
    void main() {
      float edge = min(uArena.x - abs(vWorld.x), uArena.y - abs(vWorld.z));
      if (edge < 0.) discard;
      float rim = 1. - abs(dot(normalize(vNormalWorld), normalize(cameraPosition - vWorld)));
      float a = (.07 + .2 * rim * rim) * (.45 + .55 * vLead) * (1. - .75 * vOut)
        * smoothstep(0., 9., vWorld.y) * smoothstep(0., 70., edge);
      gl_FragColor = vec4(uColor, a);
      #include <colorspace_fragment>
    }`,
});
