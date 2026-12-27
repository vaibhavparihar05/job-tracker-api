import { Link, NavLink, Navigate, Outlet, Route, Routes, useLocation } from 'react-router-dom';
import { useAuth } from './auth';
import { AnalyticsPage } from './pages/AnalyticsPage';
import { ApplicationFormPage } from './pages/ApplicationFormPage';
import { ApplicationsPage } from './pages/ApplicationsPage';
import { AuthPage } from './pages/AuthPage';
import { BoardPage } from './pages/BoardPage';
import { DashboardPage } from './pages/DashboardPage';
import { FollowUpsPage } from './pages/FollowUpsPage';
import { InterviewPrepPage } from './pages/InterviewPrepPage';
import { RemindersPage } from './pages/RemindersPage';
import { ContactsPage } from './pages/ContactsPage';

function RequireAuth() {
  const { user } = useAuth();
  const location = useLocation();
  if (!user) {
    return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  }
  return <Outlet />;
}

function Shell() {
  const { user, logout } = useAuth();
  return (
    <div className="shell">
      <a className="skip-link" href="#main">
        Skip to content
      </a>
      <header className="topbar">
        <Link to="/" className="brand">
          Job Tracker
        </Link>
        {user && (
          <>
            <nav className="main-nav" aria-label="Main">
              <NavLink to="/" end>
                Dashboard
              </NavLink>
              <NavLink to="/applications">Applications</NavLink>
              <NavLink to="/board">Board</NavLink>
              <NavLink to="/follow-ups">Follow-ups</NavLink>
              <NavLink to="/reminders">Reminders</NavLink>
              <NavLink to="/analytics">Analytics</NavLink>
              <NavLink to="/contacts">Contacts</NavLink>
            </nav>
            <div className="user-box">
              <span className="user-name" title={user.email}>
                {user.fullName}
              </span>
              <button type="button" className="button button-secondary button-small" onClick={logout}>
                Log out
              </button>
            </div>
          </>
        )}
      </header>
      <main id="main" className="content">
        <Outlet />
      </main>
      <footer className="footer">
        <p>Job Tracker — your applications, pipeline and follow-ups in one place.</p>
      </footer>
    </div>
  );
}

function NotFoundPage() {
  return (
    <section className="card">
      <h1>Page not found</h1>
      <p className="muted">That page does not exist.</p>
      <Link to="/" className="button button-primary">
        Go to dashboard
      </Link>
    </section>
  );
}

export function App() {
  return (
    <Routes>
      <Route path="/login" element={<AuthPage mode="login" />} />
      <Route path="/register" element={<AuthPage mode="register" />} />
      <Route element={<Shell />}>
        <Route element={<RequireAuth />}>
          <Route index element={<DashboardPage />} />
          <Route path="/applications" element={<ApplicationsPage />} />
          <Route path="/applications/new" element={<ApplicationFormPage />} />
          <Route path="/applications/:id/edit" element={<ApplicationFormPage />} />
          <Route path="/applications/:id/prep" element={<InterviewPrepPage />} />
          <Route path="/board" element={<BoardPage />} />
          <Route path="/follow-ups" element={<FollowUpsPage />} />
          <Route path="/reminders" element={<RemindersPage />} />
          <Route path="/analytics" element={<AnalyticsPage />} />
          <Route path="/contacts" element={<ContactsPage />} />
        </Route>
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  );
}
