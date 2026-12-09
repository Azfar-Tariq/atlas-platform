'use client';

import React, { createContext, useContext, useState, useEffect } from 'react';
import { SESSION_MARKER } from '@/lib/api/client';
import { useRouter } from 'next/navigation';
import { authApi, User, LoginRequest, RegisterRequest } from '@/lib/api/auth';

interface AuthContextType {
  user: User | null;
  loading: boolean;
  login: (data: LoginRequest) => Promise<void>;
  register: (data: RegisterRequest) => Promise<void>;
  logout: () => Promise<void>;
  refreshUser: () => Promise<void>;
}

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [loading, setLoading] = useState(true);
  const router = useRouter();

  useEffect(() => {
    let active = true;
    function onStorage(event: StorageEvent) {
      if (event.storageArea === localStorage && event.key === SESSION_MARKER) window.location.reload();
    }
    function onSessionEnded() { setUser(null); }
    window.addEventListener('storage', onStorage);
    window.addEventListener('atlas-session-ended', onSessionEnded);
    authApi.restore().catch(() => null).then(session => {
      if (active) {
        setUser(session?.user ?? null);
        setLoading(false);
      }
    });
    return () => {
      active = false;
      window.removeEventListener('storage', onStorage);
      window.removeEventListener('atlas-session-ended', onSessionEnded);
    };
  }, []);

  const refreshUser = async () => {
    const session = await authApi.restore();
    setUser(session?.user ?? null);
  };

  const login = async (data: LoginRequest) => {
    const response = await authApi.login(data);
    setUser(response.user);
    router.push('/dashboard');
  };

  const register = async (data: RegisterRequest) => {
    const response = await authApi.register(data);
    setUser(response.user);
    router.push('/dashboard');
  };

  const logout = async () => {
    await authApi.logout();
    setUser(null);
    router.push('/login');
  };

  return (
    <AuthContext.Provider value={{ user, loading, login, register, logout, refreshUser }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (context === undefined) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
}
