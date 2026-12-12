import { Component, ErrorInfo, ReactNode } from 'react';

interface State {
  error?: Error;
}

/** Keeps a crash in one page from blanking the whole app and records it for debugging. */
export class ErrorBoundary extends Component<{ children: ReactNode }, State> {
  state: State = {};

  static getDerivedStateFromError(error: Error): State {
    return { error };
  }

  componentDidCatch(error: Error, info: ErrorInfo): void {
    console.error('UI render error', error, info.componentStack);
  }

  render() {
    if (!this.state.error) return this.props.children;
    return (
      <div className="notice error" role="alert">
        <strong>This page crashed</strong>
        <span>{this.state.error.message}</span>
        <button onClick={() => this.setState({ error: undefined })}>Try again</button>
      </div>
    );
  }
}
