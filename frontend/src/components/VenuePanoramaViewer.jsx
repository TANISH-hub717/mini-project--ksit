import React, { useEffect, useRef, useState } from 'react';
import { Compass, Maximize2, Minimize2, RotateCcw, ZoomIn, ZoomOut, AlertCircle } from 'lucide-react';
import { resolveMediaUrl } from '../services/api';

const VERTEX_SHADER = `
  attribute vec2 a_position;
  varying vec2 v_uv;
  void main() {
    v_uv = a_position;
    gl_Position = vec4(a_position, 0.0, 1.0);
  }
`;

const FRAGMENT_SHADER = `
  precision mediump float;
  varying vec2 v_uv;
  uniform sampler2D u_tex;
  uniform float u_yaw;
  uniform float u_pitch;
  uniform float u_fov;
  uniform float u_aspect;
  const float PI = 3.141592653589793;

  void main() {
    float tanHalfFov = tan(u_fov * 0.5);
    vec3 dir = normalize(vec3(
      v_uv.x * u_aspect * tanHalfFov,
      v_uv.y * tanHalfFov,
      1.0
    ));

    // Pitch around X
    float cp = cos(u_pitch);
    float sp = sin(u_pitch);
    vec3 pitched = vec3(
      dir.x,
      dir.y * cp - dir.z * sp,
      dir.y * sp + dir.z * cp
    );

    // Yaw around Y
    float cy = cos(u_yaw);
    float sy = sin(u_yaw);
    vec3 world = vec3(
      pitched.x * cy + pitched.z * sy,
      pitched.y,
      -pitched.x * sy + pitched.z * cy
    );

    float lon = atan(world.x, world.z);
    float lat = asin(clamp(world.y, -1.0, 1.0));

    float u = 0.5 + lon / (2.0 * PI);
    float v = 0.5 - lat / PI;
    gl_FragColor = texture2D(u_tex, vec2(u, v));
  }
`;

export default function VenuePanoramaViewer({ panoramaUrl, caption, venueName = 'Venue' }) {
  const containerRef = useRef(null);
  const canvasRef = useRef(null);
  const dragRef = useRef({ active: false, lastX: 0, lastY: 0 });
  const viewRef = useRef({ yaw: 0, pitch: 0, fov: 1.25 });

  const [mode, setMode] = useState('webgl'); // 'webgl' | 'pan2d' | 'error'
  const [panOffset, setPanOffset] = useState({ x: 50, y: 50 });
  const [zoom2d, setZoom2d] = useState(1);
  const [isFullscreen, setIsFullscreen] = useState(false);
  const [loaded, setLoaded] = useState(false);

  const resolvedUrl = resolveMediaUrl(panoramaUrl);

  useEffect(() => {
    const onFsChange = () => {
      setIsFullscreen(Boolean(document.fullscreenElement && document.fullscreenElement === containerRef.current));
    };
    document.addEventListener('fullscreenchange', onFsChange);
    return () => document.removeEventListener('fullscreenchange', onFsChange);
  }, []);

  useEffect(() => {
    if (!resolvedUrl) return;
    let cancelled = false;
    let rafId = null;
    setLoaded(false);
    setMode('webgl');
    viewRef.current = { yaw: 0, pitch: 0, fov: 1.25 };

    const img = new Image();
    img.crossOrigin = 'anonymous';

    img.onload = () => {
      if (cancelled) return;
      const canvas = canvasRef.current;
      if (!canvas) {
        setMode('pan2d');
        setLoaded(true);
        return;
      }

      const gl = canvas.getContext('webgl') || canvas.getContext('experimental-webgl');
      if (!gl) {
        setMode('pan2d');
        setLoaded(true);
        return;
      }

      try {
        const vs = gl.createShader(gl.VERTEX_SHADER);
        gl.shaderSource(vs, VERTEX_SHADER);
        gl.compileShader(vs);

        const fs = gl.createShader(gl.FRAGMENT_SHADER);
        gl.shaderSource(fs, FRAGMENT_SHADER);
        gl.compileShader(fs);

        const prog = gl.createProgram();
        gl.attachShader(prog, vs);
        gl.attachShader(prog, fs);
        gl.linkProgram(prog);
        gl.useProgram(prog);

        const buf = gl.createBuffer();
        gl.bindBuffer(gl.ARRAY_BUFFER, buf);
        gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 1, -1, -1, 1, 1, 1]), gl.STATIC_DRAW);
        const posLoc = gl.getAttribLocation(prog, 'a_position');
        gl.enableVertexAttribArray(posLoc);
        gl.vertexAttribPointer(posLoc, 2, gl.FLOAT, false, 0, 0);

        const tex = gl.createTexture();
        gl.bindTexture(gl.TEXTURE_2D, tex);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.REPEAT);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
        gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, img);

        const uYaw = gl.getUniformLocation(prog, 'u_yaw');
        const uPitch = gl.getUniformLocation(prog, 'u_pitch');
        const uFov = gl.getUniformLocation(prog, 'u_fov');
        const uAspect = gl.getUniformLocation(prog, 'u_aspect');

        setLoaded(true);

        const render = () => {
          if (cancelled) return;
          const rect = canvas.getBoundingClientRect();
          const w = Math.max(1, Math.floor(rect.width * (window.devicePixelRatio || 1)));
          const h = Math.max(1, Math.floor(rect.height * (window.devicePixelRatio || 1)));
          if (canvas.width !== w || canvas.height !== h) {
            canvas.width = w;
            canvas.height = h;
          }
          gl.viewport(0, 0, canvas.width, canvas.height);
          gl.uniform1f(uYaw, viewRef.current.yaw);
          gl.uniform1f(uPitch, viewRef.current.pitch);
          gl.uniform1f(uFov, viewRef.current.fov);
          gl.uniform1f(uAspect, canvas.width / Math.max(1, canvas.height));
          gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
          rafId = requestAnimationFrame(render);
        };
        rafId = requestAnimationFrame(render);
      } catch {
        // CORS-restricted external host or WebGL texture restriction -> 2D pan fallback
        setMode('pan2d');
        setLoaded(true);
      }
    };

    img.onerror = () => {
      if (cancelled) return;
      // Retry without crossOrigin using 2D pan fallback in case remote host blocks CORS anonymous requests
      const fallbackProbe = new Image();
      fallbackProbe.onload = () => {
        if (!cancelled) {
          setMode('pan2d');
          setLoaded(true);
        }
      };
      fallbackProbe.onerror = () => {
        if (!cancelled) {
          setMode('error');
          setLoaded(true);
        }
      };
      fallbackProbe.src = resolvedUrl;
    };

    img.src = resolvedUrl;

    return () => {
      cancelled = true;
      if (rafId) cancelAnimationFrame(rafId);
    };
  }, [resolvedUrl]);

  if (!panoramaUrl) {
    return (
      <div className="panorama-empty-fallback">
        <Compass size={28} />
        <div>
          <strong>No 360° Panorama Available</strong>
          <p>This facility does not have an equirectangular 360° view uploaded yet.</p>
        </div>
      </div>
    );
  }

  const handlePointerDown = (e) => {
    const clientX = e.touches ? e.touches[0].clientX : e.clientX;
    const clientY = e.touches ? e.touches[0].clientY : e.clientY;
    dragRef.current = { active: true, lastX: clientX, lastY: clientY };
  };

  const handlePointerMove = (e) => {
    if (!dragRef.current.active) return;
    const clientX = e.touches ? e.touches[0].clientX : e.clientX;
    const clientY = e.touches ? e.touches[0].clientY : e.clientY;
    const dx = clientX - dragRef.current.lastX;
    const dy = clientY - dragRef.current.lastY;
    dragRef.current.lastX = clientX;
    dragRef.current.lastY = clientY;

    if (mode === 'webgl') {
      viewRef.current.yaw -= dx * 0.005;
      viewRef.current.pitch = Math.max(-1.35, Math.min(1.35, viewRef.current.pitch + dy * 0.005));
    } else if (mode === 'pan2d') {
      setPanOffset((prev) => ({
        x: (prev.x - dx * 0.15 + 100) % 100,
        y: Math.max(0, Math.min(100, prev.y - dy * 0.15))
      }));
    }
  };

  const handlePointerUp = () => {
    dragRef.current.active = false;
  };

  const handleZoom = (delta) => {
    if (mode === 'webgl') {
      viewRef.current.fov = Math.max(0.55, Math.min(1.75, viewRef.current.fov + delta));
    } else {
      setZoom2d((z) => Math.max(1, Math.min(2.2, z - delta)));
    }
  };

  const handleReset = () => {
    viewRef.current = { yaw: 0, pitch: 0, fov: 1.25 };
    setPanOffset({ x: 50, y: 50 });
    setZoom2d(1);
  };

  const toggleFullscreen = async () => {
    if (!containerRef.current) return;
    if (!document.fullscreenElement) {
      await containerRef.current.requestFullscreen?.().catch(() => {});
    } else {
      await document.exitFullscreen?.().catch(() => {});
    }
  };

  return (
    <div
      ref={containerRef}
      className={`panorama-viewer-shell ${isFullscreen ? 'is-fullscreen' : ''}`}
      onMouseDown={handlePointerDown}
      onMouseMove={handlePointerMove}
      onMouseUp={handlePointerUp}
      onMouseLeave={handlePointerUp}
      onTouchStart={handlePointerDown}
      onTouchMove={handlePointerMove}
      onTouchEnd={handlePointerUp}
      role="region"
      aria-label={`${venueName} 360 degree panorama`}
      tabIndex={0}
      onKeyDown={(e) => {
        if (!['ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown'].includes(e.key)) return;
        e.preventDefault();
        if (mode === 'webgl') {
          if (e.key === 'ArrowLeft') viewRef.current.yaw -= 0.12;
          if (e.key === 'ArrowRight') viewRef.current.yaw += 0.12;
          if (e.key === 'ArrowUp') viewRef.current.pitch = Math.min(1.35, viewRef.current.pitch + 0.08);
          if (e.key === 'ArrowDown') viewRef.current.pitch = Math.max(-1.35, viewRef.current.pitch - 0.08);
        } else if (mode === 'pan2d') {
          setPanOffset((prev) => ({
            x: (prev.x + (e.key === 'ArrowLeft' ? -4 : e.key === 'ArrowRight' ? 4 : 0) + 100) % 100,
            y: Math.max(0, Math.min(100, prev.y + (e.key === 'ArrowUp' ? -4 : e.key === 'ArrowDown' ? 4 : 0)))
          }));
        }
      }}
    >
      {mode === 'error' ? (
        <div className="panorama-empty-fallback">
          <AlertCircle size={26} />
          <div>
            <strong>Unable to Load 360° Panorama</strong>
            <p>The panorama image could not be loaded.</p>
          </div>
        </div>
      ) : mode === 'webgl' ? (
        <canvas ref={canvasRef} className="panorama-canvas" />
      ) : (
        <div
          className="panorama-pan2d"
          style={{
            backgroundImage: `url("${resolvedUrl}")`,
            backgroundPosition: `${panOffset.x}% ${panOffset.y}%`,
            backgroundSize: `${Math.round(zoom2d * 220)}% auto`
          }}
        />
      )}

      {!loaded && mode !== 'error' && (
        <div className="panorama-loading-badge">Loading 360° view...</div>
      )}

      <div className="panorama-hud-top">
        <span className="panorama-badge">
          <Compass size={14} /> 360° Interactive View &bull; Drag to explore
        </span>
        <div className="panorama-controls">
          <button type="button" className="panorama-ctrl-btn" onClick={() => handleZoom(-0.18)} title="Zoom in" aria-label="Zoom in">
            <ZoomIn size={15} />
          </button>
          <button type="button" className="panorama-ctrl-btn" onClick={() => handleZoom(0.18)} title="Zoom out" aria-label="Zoom out">
            <ZoomOut size={15} />
          </button>
          <button type="button" className="panorama-ctrl-btn" onClick={handleReset} title="Reset view" aria-label="Reset view">
            <RotateCcw size={15} />
          </button>
          <button type="button" className="panorama-ctrl-btn" onClick={toggleFullscreen} title="Toggle fullscreen" aria-label="Toggle fullscreen">
            {isFullscreen ? <Minimize2 size={15} /> : <Maximize2 size={15} />}
          </button>
        </div>
      </div>

      {caption && <div className="panorama-caption-bar">{caption}</div>}
    </div>
  );
}
