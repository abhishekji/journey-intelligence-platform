import { Link } from 'react-router-dom';

export default function NotFoundPage() {
  return (
    <div className="notice">
      <strong>Page not found</strong>
      <Link to="/">Back to dashboard</Link>
    </div>
  );
}
