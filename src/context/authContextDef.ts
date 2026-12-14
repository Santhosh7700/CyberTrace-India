import { createContext } from 'react';

export type UserRole = 'citizen' | 'investigator' | 'admin';

export interface UserProfile {
  fullName: string;
  email: string;
  mobile: string;
  registeredAt: string;
  role: 'citizen';
}

export interface InvestigatorProfile {
  cyberId: string;
  badgeNumber: string;
  name: string;
  rank: string;
  unit: string;
  role: 'investigator';
  lastActive: string;
  email?: string;
}

export interface AdminProfile {
  adminId: string;
  name: string;
  role: 'admin';
  department: string;
  clearanceLevel: string;
  lastActive: string;
  email?: string;
}

export type AuthUser = UserProfile | InvestigatorProfile | AdminProfile;

export interface AuthResponse {
  success: boolean;
  error?: string;
}

export interface AuthContextType {
  currentUser: AuthUser | null;
  isAuthenticated: boolean;
  isLoading: boolean;
  userRole: UserRole | null;
  registeredUsersCount: number;
  register: (data: {
    fullName: string;
    email: string;
    mobile: string;
    password: string;
  }) => Promise<AuthResponse>;
  login: (email: string, password: string) => Promise<AuthResponse>;
  loginInvestigator: (email: string, password: string) => Promise<AuthResponse>;
  loginAdmin: (email: string, password: string) => Promise<AuthResponse>;
  logout: () => Promise<void>;
}

export const AuthContext = createContext<AuthContextType | undefined>(undefined);
