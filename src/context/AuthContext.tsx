import React, { useEffect, useState } from 'react';
import {
  AuthContext,
  type UserProfile,
  type InvestigatorProfile,
  type AdminProfile,
  type AuthUser,
  type AuthResponse,
  type UserRole,
} from './authContextDef';
import {
  apiRequest,
  clearToken,
  getToken,
  setOnUnauthorized,
  setToken,
  ApiError,
} from '../services/apiClient';

interface BackendUserSummary {
  id: number;
  email: string;
  role: string;
  accountStatus: string;
  fullName?: string | null;
  mobile?: string | null;
  cyberId?: string | null;
  badgeNumber?: string | null;
  displayName?: string | null;
  rankTitle?: string | null;
  department?: string | null;
}

interface BackendAuthResponse {
  accessToken: string;
  tokenType: string;
  expiresInMs: number;
  user: BackendUserSummary;
}

function normalizeRole(role: string): UserRole | null {
  const upper = role?.trim().toUpperCase();
  if (upper === 'CITIZEN') return 'citizen';
  if (upper === 'INVESTIGATOR') return 'investigator';
  if (upper === 'ADMIN') return 'admin';
  return null;
}

function mapBackendUser(user: BackendUserSummary): AuthUser {
  const role = normalizeRole(user.role);
  const nowLabel = new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });

  if (role === 'investigator') {
    const profile: InvestigatorProfile = {
      cyberId: user.cyberId || user.email,
      badgeNumber: user.badgeNumber || 'N/A',
      name: user.displayName || user.email,
      rank: user.rankTitle || 'Investigator',
      unit: user.department || 'Cyber Crime Cell',
      role: 'investigator',
      lastActive: nowLabel,
      email: user.email,
    };
    return profile;
  }

  if (role === 'admin') {
    const profile: AdminProfile = {
      adminId: user.email,
      name: user.displayName || 'System Administrator',
      role: 'admin',
      department: user.department || 'CyberTrace Directorate',
      clearanceLevel: 'Level 5 — Directorate',
      lastActive: nowLabel,
      email: user.email,
    };
    return profile;
  }

  const citizen: UserProfile = {
    fullName: user.fullName || user.email,
    email: user.email,
    mobile: user.mobile || '',
    registeredAt: nowLabel,
    role: 'citizen',
  };
  return citizen;
}

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [currentUser, setCurrentUser] = useState<AuthUser | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(() => Boolean(getToken()));

  useEffect(() => {
    setOnUnauthorized(() => {
      setCurrentUser(null);
    });
    return () => setOnUnauthorized(null);
  }, []);

  useEffect(() => {
    const token = getToken();
    if (!token) {
      setIsLoading(false);
      return;
    }

    let cancelled = false;
    apiRequest<BackendUserSummary>('/api/auth/me')
      .then((user) => {
        if (!cancelled) {
          setCurrentUser(mapBackendUser(user));
        }
      })
      .catch(() => {
        clearToken();
        if (!cancelled) {
          setCurrentUser(null);
        }
      })
      .finally(() => {
        if (!cancelled) {
          setIsLoading(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, []);

  const register = async ({
    fullName,
    email,
    mobile,
    password,
  }: {
    fullName: string;
    email: string;
    mobile: string;
    password: string;
  }): Promise<AuthResponse> => {
    try {
      const res = await apiRequest<BackendAuthResponse>('/api/auth/register', {
        method: 'POST',
        body: JSON.stringify({
          fullName: fullName.trim(),
          email: email.trim().toLowerCase(),
          mobile: mobile.trim().replace(/[\s-]/g, ''),
          password,
        }),
      });
      setToken(res.accessToken);
      setCurrentUser(mapBackendUser(res.user));
      return { success: true };
    } catch (err) {
      const message = err instanceof ApiError ? err.message : 'Registration failed. Please try again.';
      return { success: false, error: message };
    }
  };

  const loginWithExpectedRole = async (
    email: string,
    password: string,
    expectedRole: UserRole
  ): Promise<AuthResponse> => {
    try {
      const res = await apiRequest<BackendAuthResponse>('/api/auth/login', {
        method: 'POST',
        body: JSON.stringify({
          email: email.trim().toLowerCase(),
          password,
        }),
      });

      const actualRole = normalizeRole(res.user.role);
      if (actualRole !== expectedRole) {
        clearToken();
        setCurrentUser(null);
        return {
          success: false,
          error: `This account is registered as ${actualRole ?? 'another role'}, not ${expectedRole}. Please use the matching login tab.`,
        };
      }

      setToken(res.accessToken);
      setCurrentUser(mapBackendUser(res.user));
      return { success: true };
    } catch (err) {
      const message = err instanceof ApiError ? err.message : 'Authentication failed. Please try again.';
      return { success: false, error: message };
    }
  };

  const login = (email: string, password: string): Promise<AuthResponse> =>
    loginWithExpectedRole(email, password, 'citizen');

  const loginInvestigator = (email: string, password: string): Promise<AuthResponse> =>
    loginWithExpectedRole(email, password, 'investigator');

  const loginAdmin = (email: string, password: string): Promise<AuthResponse> =>
    loginWithExpectedRole(email, password, 'admin');

  const logout = async (): Promise<void> => {
    try {
      if (getToken()) {
        await apiRequest('/api/auth/logout', { method: 'POST' });
      }
    } catch {
      // Best-effort logout; always clear local token
    } finally {
      clearToken();
      setCurrentUser(null);
    }
  };

  return (
    <AuthContext.Provider
      value={{
        currentUser,
        isAuthenticated: currentUser !== null,
        isLoading,
        userRole: currentUser ? currentUser.role : null,
        registeredUsersCount: 0,
        register,
        login,
        loginInvestigator,
        loginAdmin,
        logout,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};
