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

    float u = fract(0.5 + lon / (2.0 * PI));
    float v = 0.5 - lat / PI;
    gl_FragColor = texture2D(u_tex, vec2(u, v));
  }
`;

function fitTextureSource(img, maxTexSize) {
  const w = img.naturalWidth || img.width;
  const h = img.naturalHeight || img.height;
  if (!maxTexSize || (w <= maxTexSize && h <= maxTexSize)) {
    return img;
  }
  const scale = Math.min(maxTexSize / w, maxTexSize / h);
  const targetW = Math.max(2, Math.floor(w * scale));
  const targetH = Math.max(1, Math.floor(h * scale));
  const offscreen = document.createElement('canvas');
  offscreen.width = targetW;
  offscreen.height = targetH;
  const ctx = offscreen.getContext('2d');
  if (!ctx) return img;
  ctx.drawImage(img, 0, 0, targetW, targetH);
  return offscreen;
}

export default function VenuePanoramaViewer({
  panoramaUrl,
  caption,
  venueName = 'Venue',
  autoRotate = false,
  rotationDurationMs = 10000,
  autoPaused = false,
  compactHero = false,
  onRevolutionComplete,
  onInteraction,
  onInteractionStart,
  onInteractionEnd,
  onLoadError
}) {
  const containerRef = useRef(null);
  const canvasRef = useRef(null);
  const dragRef = useRef({ active: false, lastX: 0, lastY: 0 });
  const viewRef = useRef({ yaw: 0, pitch: 0, fov: 1.25 });
  const autoProgressRef = useRef({ radians: 0, panUnits: 0, completed: false, lastTs: null });

  const autoRotateRef = useRef(autoRotate);
  const autoPausedRef = useRef(autoPaused);
  const rotationDurationRef = useRef(rotationDurationMs);
  const onRevolutionCompleteRef = useRef(onRevolutionComplete);
  const onInteractionRef = useRef(onInteraction);
  const onInteractionStartRef = useRef(onInteractionStart);
  const onInteractionEndRef = useRef(onInteractionEnd);
  const onLoadErrorRef = useRef(onLoadError);

  useEffect(() => {
    autoRotateRef.current = autoRotate;
    autoPausedRef.current = autoPaused;
    rotationDurationRef.current = rotationDurationMs;
    onRevolutionCompleteRef.current = onRevolutionComplete;
    onInteractionRef.current = onInteraction;
    onInteractionStartRef.current = onInteractionStart;
    onInteractionEndRef.current = onInteractionEnd;
    onLoadErrorRef.current = onLoadError;
  }, [
    autoRotate,
    autoPaused,
    rotationDurationMs,
    onRevolutionComplete,
    onInteraction,
    onInteractionStart,
    onInteractionEnd,
    onLoadError
  ]);

  const [mode, setMode] = useState('webgl'); // 'webgl' | 'pan2d' | 'error'
  const [panOffset, setPanOffset] = useState({ x: 50, y: 50 });
  const [zoom2d, setZoom2d] = useState(1);
  const [isFullscreen, setIsFullscreen] = useState(false);
  const [loaded, setLoaded] = useState(false);
  const [statusNotice, setStatusNotice] = useState('');
  const [errorDetail, setErrorDetail] = useState('');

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
    let glCleanup = null;

    setLoaded(false);
    setMode('webgl');
    setStatusNotice('');
    setErrorDetail('');
    setPanOffset({ x: 50, y: 50 });
    setZoom2d(1);
    viewRef.current = { yaw: 0, pitch: 0, fov: 1.25 };
    autoProgressRef.current = { radians: 0, panUnits: 0, completed: false, lastTs: null };

    const img = new Image();
    img.crossOrigin = 'anonymous';

    img.onload = () => {
      if (cancelled) return;
      const canvas = canvasRef.current;
      if (!canvas) {
        setMode('pan2d');
        setStatusNotice('WebGL canvas unavailable; displaying 2D pan preview.');
        setLoaded(true);
        return;
      }

      const gl = canvas.getContext('webgl', { antialias: true, powerPreference: 'default' })
        || canvas.getContext('experimental-webgl');
      if (!gl) {
        setMode('pan2d');
        setStatusNotice('WebGL is not supported by this browser; displaying 2D pan preview.');
        setLoaded(true);
        return;
      }

      let vs = null;
      let fs = null;
      let prog = null;
      let buf = null;
      let tex = null;

      try {
        vs = gl.createShader(gl.VERTEX_SHADER);
        gl.shaderSource(vs, VERTEX_SHADER);
        gl.compileShader(vs);
        if (!gl.getShaderParameter(vs, gl.COMPILE_STATUS)) {
          throw new Error(gl.getShaderInfoLog(vs) || 'Vertex shader compile failed');
        }

        fs = gl.createShader(gl.FRAGMENT_SHADER);
        gl.shaderSource(fs, FRAGMENT_SHADER);
        gl.compileShader(fs);
        if (!gl.getShaderParameter(fs, gl.COMPILE_STATUS)) {
          throw new Error(gl.getShaderInfoLog(fs) || 'Fragment shader compile failed');
        }

        prog = gl.createProgram();
        gl.attachShader(prog, vs);
        gl.attachShader(prog, fs);
        gl.linkProgram(prog);
        if (!gl.getProgramParameter(prog, gl.LINK_STATUS)) {
          throw new Error(gl.getProgramInfoLog(prog) || 'WebGL program link failed');
        }
        gl.useProgram(prog);

        buf = gl.createBuffer();
        gl.bindBuffer(gl.ARRAY_BUFFER, buf);
        gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 1, -1, -1, 1, 1, 1]), gl.STATIC_DRAW);
        const posLoc = gl.getAttribLocation(prog, 'a_position');
        gl.enableVertexAttribArray(posLoc);
        gl.vertexAttribPointer(posLoc, 2, gl.FLOAT, false, 0, 0);

        const maxTexSize = gl.getParameter(gl.MAX_TEXTURE_SIZE) || 4096;
        const texSource = fitTextureSource(img, maxTexSize);

        tex = gl.createTexture();
        gl.activeTexture(gl.TEXTURE0);
        gl.bindTexture(gl.TEXTURE_2D, tex);
        gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, 0);
        // WebGL 1.0 requires CLAMP_TO_EDGE for non-power-of-two textures (e.g. 1774x887);
        // horizontal 360-degree wrap-around is handled in the fragment shader via fract(u).
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
        gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, texSource);

        const uTex = gl.getUniformLocation(prog, 'u_tex');
        if (uTex) gl.uniform1i(uTex, 0);

        const glErr = gl.getError();
        if (glErr !== gl.NO_ERROR) {
          throw new Error(`WebGL texture error (${glErr})`);
        }

        const uYaw = gl.getUniformLocation(prog, 'u_yaw');
        const uPitch = gl.getUniformLocation(prog, 'u_pitch');
        const uFov = gl.getUniformLocation(prog, 'u_fov');
        const uAspect = gl.getUniformLocation(prog, 'u_aspect');

        glCleanup = () => {
          try {
            if (tex) gl.deleteTexture(tex);
            if (buf) gl.deleteBuffer(buf);
            if (prog) gl.deleteProgram(prog);
            if (vs) gl.deleteShader(vs);
            if (fs) gl.deleteShader(fs);
          } catch {
            // Ignore context loss during teardown
          }
        };

        const drawFrame = () => {
          const rect = canvas.getBoundingClientRect();
          if (rect.width > 0 && rect.height > 0) {
            const dpr = Math.min(window.devicePixelRatio || 1, 2);
            const w = Math.max(1, Math.floor(rect.width * dpr));
            const h = Math.max(1, Math.floor(rect.height * dpr));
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
          }
        };

        drawFrame();
        setLoaded(true);

        const render = (now) => {
          if (cancelled) return;
          if (
            autoRotateRef.current &&
            !autoPausedRef.current &&
            !dragRef.current.active &&
            !autoProgressRef.current.completed
          ) {
            if (autoProgressRef.current.lastTs == null) {
              autoProgressRef.current.lastTs = now;
            } else {
              const dtMs = Math.min(100, Math.max(0, now - autoProgressRef.current.lastTs));
              autoProgressRef.current.lastTs = now;
              const step = (dtMs * (Math.PI * 2)) / Math.max(3000, rotationDurationRef.current);
              viewRef.current.yaw += step;
              autoProgressRef.current.radians += step;
              if (autoProgressRef.current.radians >= Math.PI * 2) {
                autoProgressRef.current.completed = true;
                onRevolutionCompleteRef.current?.();
              }
            }
          } else {
            autoProgressRef.current.lastTs = null;
          }
          drawFrame();
          rafId = requestAnimationFrame(render);
        };
        rafId = requestAnimationFrame(render);
      } catch {
        if (glCleanup) glCleanup();
        setMode('pan2d');
        setStatusNotice('WebGL texture rendering failed on this device; displaying 2D pan preview.');
        setLoaded(true);
      }
    };

    img.onerror = () => {
      if (cancelled) return;
      // Retry without crossOrigin to distinguish CORS-blocked hosts from broken/unreachable URLs
      const fallbackProbe = new Image();
      fallbackProbe.onload = () => {
        if (!cancelled) {
          setMode('pan2d');
          setStatusNotice('External host blocks cross-origin 360° WebGL access. Showing 2D pan preview — upload the panorama file directly for full 360° view.');
          setLoaded(true);
        }
      };
      fallbackProbe.onerror = () => {
        if (!cancelled) {
          setMode('error');
          setErrorDetail('The panorama image could not be loaded. Verify the URL is accessible or upload the file directly.');
          setLoaded(true);
          onLoadErrorRef.current?.();
        }
      };
      fallbackProbe.src = resolvedUrl;
    };

    img.src = resolvedUrl;

    return () => {
      cancelled = true;
      if (rafId) cancelAnimationFrame(rafId);
      if (glCleanup) glCleanup();
    };
  }, [resolvedUrl]);

  useEffect(() => {
    if (mode !== 'pan2d' || !loaded || !autoRotate || autoPaused) return;
    let cancelled = false;
    let rafId = null;
    let lastTs = null;

    const stepPan2d = (now) => {
      if (cancelled) return;
      if (!dragRef.current.active && !autoProgressRef.current.completed) {
        if (lastTs != null) {
          const dtMs = Math.min(100, Math.max(0, now - lastTs));
          const deltaPct = (dtMs * 100) / Math.max(3000, rotationDurationRef.current);
          autoProgressRef.current.panUnits += deltaPct;
          setPanOffset((prev) => ({
            ...prev,
            x: (prev.x + deltaPct) % 100
          }));
          if (autoProgressRef.current.panUnits >= 100) {
            autoProgressRef.current.completed = true;
            onRevolutionCompleteRef.current?.();
            return;
          }
        }
        lastTs = now;
      } else {
        lastTs = null;
      }
      rafId = requestAnimationFrame(stepPan2d);
    };

    rafId = requestAnimationFrame(stepPan2d);
    return () => {
      cancelled = true;
      if (rafId) cancelAnimationFrame(rafId);
    };
  }, [mode, loaded, autoRotate, autoPaused]);

  useEffect(() => {
    const finishActiveDrag = () => {
      if (!dragRef.current.active) return;
      dragRef.current.active = false;
      onInteractionEndRef.current?.();
    };
    window.addEventListener('mouseup', finishActiveDrag);
    window.addEventListener('touchend', finishActiveDrag);
    window.addEventListener('touchcancel', finishActiveDrag);
    return () => {
      window.removeEventListener('mouseup', finishActiveDrag);
      window.removeEventListener('touchend', finishActiveDrag);
      window.removeEventListener('touchcancel', finishActiveDrag);
    };
  }, []);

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
    if (mode === 'error') return;
    const clientX = e.touches ? e.touches[0].clientX : e.clientX;
    const clientY = e.touches ? e.touches[0].clientY : e.clientY;
    dragRef.current = { active: true, lastX: clientX, lastY: clientY };
    onInteractionStartRef.current?.();
    onInteractionRef.current?.();
  };

  const handlePointerMove = (e) => {
    if (!dragRef.current.active || mode === 'error') return;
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
    if (!dragRef.current.active) return;
    dragRef.current.active = false;
    onInteractionEndRef.current?.();
  };

  const handleZoom = (delta) => {
    if (mode === 'webgl') {
      viewRef.current.fov = Math.max(0.55, Math.min(1.75, viewRef.current.fov + delta));
    } else if (mode === 'pan2d') {
      setZoom2d((z) => Math.max(1, Math.min(2.2, z - delta)));
    }
  };

  const handleReset = () => {
    viewRef.current = { yaw: 0, pitch: 0, fov: 1.25 };
    autoProgressRef.current = { radians: 0, panUnits: 0, completed: false, lastTs: null };
    setPanOffset({ x: 50, y: 50 });
    setZoom2d(1);
    onInteractionRef.current?.();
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
      className={`panorama-viewer-shell ${isFullscreen ? 'is-fullscreen' : ''} ${compactHero ? 'is-hero-compact' : ''}`}
      onMouseDown={handlePointerDown}
      onMouseMove={handlePointerMove}
      onMouseUp={handlePointerUp}
      onMouseLeave={handlePointerUp}
      onTouchStart={handlePointerDown}
      onTouchMove={handlePointerMove}
      onTouchEnd={handlePointerUp}
      onTouchCancel={handlePointerUp}
      role="region"
      aria-label={`${venueName} 360 degree panorama`}
      tabIndex={0}
      onKeyDown={(e) => {
        if (mode === 'error' || !['ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown'].includes(e.key)) return;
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
        <div className="panorama-empty-fallback panorama-error-state">
          <AlertCircle size={28} />
          <div>
            <strong>Unable to Load 360° Panorama</strong>
            <p>{errorDetail || 'The panorama image could not be loaded.'}</p>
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

      {mode !== 'error' && (
        <div className="panorama-hud-top">
          <span className="panorama-badge">
            <Compass size={14} />{' '}
            {compactHero
              ? (mode === 'webgl' ? '360° Auto Preview • Drag to explore' : '360° Preview • Drag to pan')
              : (mode === 'webgl' ? '360° Interactive View • Drag to explore' : '2D Pan Preview • Drag to pan')}
          </span>
          {!compactHero && (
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
          )}
        </div>
      )}

      {statusNotice && mode === 'pan2d' && !compactHero && (
        <div className="panorama-cors-notice" role="status">
          <AlertCircle size={13} />
          <span>{statusNotice}</span>
        </div>
      )}

      {caption && mode !== 'error' && !compactHero && <div className="panorama-caption-bar">{caption}</div>}
    </div>
  );
}
