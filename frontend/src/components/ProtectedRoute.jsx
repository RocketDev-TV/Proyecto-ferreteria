import { Navigate } from 'react-router-dom';
import { getDefaultRouteByRole, getSession } from '../utils/auth';

export default function ProtectedRoute({ allowedRoles, children }) {
  const session = getSession();

  if (!session) {
    return <Navigate to="/" replace />;
  }

  if (allowedRoles && !allowedRoles.includes(session.rol)) {
    return <Navigate to={getDefaultRouteByRole(session.rol)} replace />;
  }

  return children;
}