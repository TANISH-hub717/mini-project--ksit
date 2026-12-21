import React, { useState, useEffect } from 'react';
import { api } from '../services/api';
import { AuthContext } from './authContextDef';

const TOKEN_KEY = 'college_venue_token';
const USER_KEY = 'college_venue_user';

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [token, setToken] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    const initializeAuth = async () => {
      const storedToken = localStorage.getItem(TOKEN_KEY);
      const storedUser = localStorage.getItem(USER_KEY);

      if (storedToken && storedUser) {
        try {
          setToken(storedToken);
          setUser(JSON.parse(storedUser));
          // Refresh profile from backend to verify token validity
          const profileRes = await api.getProfile();
          if (profileRes.success && profileRes.data) {
            setUser(profileRes.data);
            localStorage.setItem(USER_KEY, JSON.stringify(profileRes.data));
          }
        } catch (err) {
          console.warn('Session expired or invalid token:', err.message);
          localStorage.removeItem(TOKEN_KEY);
          localStorage.removeItem(USER_KEY);
          setToken(null);
          setUser(null);
        }
      }
      setLoading(false);
    };

    initializeAuth();

    const handleSessionExpired = () => {
      localStorage.removeItem(TOKEN_KEY);
      localStorage.removeItem(USER_KEY);
      setToken(null);
      setUser(null);
    };
    window.addEventListener('ksit-session-expired', handleSessionExpired);
    return () => window.removeEventListener('ksit-session-expired', handleSessionExpired);
  }, []);

  const login = async (email, password) => {
    const res = await api.login({ email, password });
    if (res.success && res.data) {
      const { token: jwtToken, user: userProfile } = res.data;
      setToken(jwtToken);
      setUser(userProfile);
      localStorage.setItem(TOKEN_KEY, jwtToken);
      localStorage.setItem(USER_KEY, JSON.stringify(userProfile));
      return userProfile;
    }
    throw new Error(res.message || 'Login failed');
  };

  const register = async (registrationData) => {
    const res = await api.register(registrationData);
    if (res.success && res.data) {
      const { token: jwtToken, user: userProfile } = res.data;
      if (!jwtToken) {
        return { pendingApproval: true, user: userProfile, message: res.message };
      }
      setToken(jwtToken);
      setUser(userProfile);
      localStorage.setItem(TOKEN_KEY, jwtToken);
      localStorage.setItem(USER_KEY, JSON.stringify(userProfile));
      return userProfile;
    }
    throw new Error(res.message || 'Registration failed');
  };

  const bootstrapAdmin = async (adminData) => {
    const res = await api.bootstrapAdmin(adminData);
    if (res.success && res.data) {
      const { token: jwtToken, user: userProfile } = res.data;
      setToken(jwtToken);
      setUser(userProfile);
      localStorage.setItem(TOKEN_KEY, jwtToken);
      localStorage.setItem(USER_KEY, JSON.stringify(userProfile));
      return userProfile;
    }
    throw new Error(res.message || 'Admin bootstrap failed');
  };

  const updateProfile = async (profileData) => {
    const res = await api.updateProfile(profileData);
    if (res.success && res.data) {
      setUser(res.data);
      localStorage.setItem(USER_KEY, JSON.stringify(res.data));
      return res.data;
    }
    throw new Error(res.message || 'Profile update failed');
  };

  const changePassword = async (currentPassword, newPassword, verificationCode) => {
    const res = await api.changePassword({ currentPassword, newPassword, verificationCode });
    if (!res.success) {
      throw new Error(res.message || 'Password change failed');
    }
    if (res.data) {
      setUser(res.data);
      localStorage.setItem(USER_KEY, JSON.stringify(res.data));
    }
    return res.data;
  };

  const loginWithFirebaseToken = async (idToken) => {
    const res = await api.firebaseSync(idToken);
    if (res.success && res.data) {
      const { token: jwtToken, user: userProfile } = res.data;
      if (!jwtToken) {
        return { pendingApproval: true, user: userProfile, message: res.message };
      }
      setToken(jwtToken);
      setUser(userProfile);
      localStorage.setItem(TOKEN_KEY, jwtToken);
      localStorage.setItem(USER_KEY, JSON.stringify(userProfile));
      return userProfile;
    }
    throw new Error(res.message || 'Firebase synchronization failed');
  };

  const saveOnboardingDraft = async (draftData) => {
    const res = await api.saveOnboardingDraft(draftData);
    if (res.success && res.data) {
      setUser(res.data);
      localStorage.setItem(USER_KEY, JSON.stringify(res.data));
      return res.data;
    }
    throw new Error(res.message || 'Could not save onboarding progress');
  };

  const completeGoogleProfile = async (profileData) => {
    const res = await api.completeGoogleProfile(profileData);
    if (res.success && res.data) {
      const completedUser = res.data.user;
      logout();
      return {
        pendingApproval: true,
        user: completedUser,
        message: res.message
      };
    }
    throw new Error(res.message || 'Profile completion failed');
  };

  const transferAdminRole = async (transferData) => {
    const res = await api.transferAdminRole(transferData);
    if (res.success && res.data) {
      const { token: nextToken, user: nextUser } = res.data;
      setToken(nextToken);
      setUser(nextUser);
      localStorage.setItem(TOKEN_KEY, nextToken);
      localStorage.setItem(USER_KEY, JSON.stringify(nextUser));
      return res;
    }
    throw new Error(res.message || 'Administrator role transfer failed');
  };

  const logout = () => {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(USER_KEY);
    setToken(null);
    setUser(null);
  };

  const isAdmin = user?.role === 'ROLE_ADMIN';
  const isFaculty = user?.role === 'ROLE_FACULTY';
  const isAuthenticated = !!token && !!user;
  const isOnboarding = Boolean(isAuthenticated && isFaculty && user?.profileCompleted === false);

  const value = {
    user,
    token,
    loading,
    isAuthenticated,
    isAdmin,
    isFaculty,
    isOnboarding,
    login,
    loginWithFirebaseToken,
    register,
    bootstrapAdmin,
    updateProfile,
    changePassword,
    saveOnboardingDraft,
    completeGoogleProfile,
    transferAdminRole,
    logout
  };

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export { useAuth } from './useAuth';
