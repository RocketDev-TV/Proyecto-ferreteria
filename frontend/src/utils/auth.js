export function isTokenExpired(token) {
  if (!token) return true;
  try {
    const parts = token.split('.');
    if (parts.length !== 3) return true;
    const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
    const payload = JSON.parse(atob(base64));
    if (!payload.exp) return true;
    return payload.exp * 1000 <= Date.now();
  } catch {
    return true;
  }
}

export function getSession() {
  const token = localStorage.getItem('token');
  const rol = localStorage.getItem('rol');
  const nombreCompleto = localStorage.getItem('nombreCompleto');
  const idUsuarioRaw = localStorage.getItem('idUsuario');
  const idUsuario = idUsuarioRaw ? Number(idUsuarioRaw) : null;

  if (!token || !rol || isTokenExpired(token)) {
    localStorage.clear();
    return null;
  }

  return { token, rol, nombreCompleto: nombreCompleto || 'Usuario', idUsuario };
}

export function getDefaultRouteByRole(rol) {
  if (rol === 'CAJERO') return '/ventas';
  if (rol === 'ALMACENISTA') return '/lotes';
  return '/dashboard';
}

export async function authFetch(url, options = {}) {
  const session = getSession();
  if (!session) {
    window.location.replace('/');
    throw new Error('Sesión expirada');
  }

  const headers = {
    ...(options.headers || {}),
    Authorization: `Bearer ${session.token}`
  };

  const response = await fetch(url, { ...options, headers });

  if (response.status === 401) {
    localStorage.clear();
    window.location.replace('/');
    throw new Error('Sesión expirada');
  }

  return response;
}