import './globals.css';
import type { Metadata } from 'next';

import { AuthProvider } from '@/contexts/AuthContext';

export const metadata: Metadata = {
  title: 'Atlas Platform',
  description: 'Organization requests and approvals',
};

export default function RootLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <html lang="en">
      <body className="font-sans antialiased">
        <AuthProvider>{children}</AuthProvider>
      </body>
    </html>
  );
}
