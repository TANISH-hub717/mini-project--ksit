const BASE_URL = import.meta.env.VITE_API_BASE_URL 
  || (typeof window !== 'undefined' && window.location.hostname !== 'localhost' && window.location.hostname !== '127.0.0.1'
      ? 'https://campus-booking-x00p.onrender.com/api' 
      : 'http://localhost:8080/api');

const API_ORIGIN = BASE_URL.replace(/\/api\/?$/, '');

export function resolveMediaUrl(url) {
  if (!url) return '';
  if (url.startsWith('http://') || url.startsWith('https://') || url.startsWith('blob:')) {
    return url;
  }
  if (url.startsWith('/')) {
    return `${API_ORIGIN}${url}`;
  }
  return url;
}

async function request(endpoint, options = {}, customToken = null) {
  const url = `${BASE_URL}${endpoint}`;
  const token = customToken || localStorage.getItem('college_venue_token');

  const isFormData = typeof FormData !== 'undefined' && options.body instanceof FormData;
  const headers = {
    ...(isFormData ? {} : { 'Content-Type': 'application/json' }),
    ...(options.headers || {})
  };

  if (token) {
    headers['Authorization'] = `Bearer ${token}`;
  }

  const config = {
    ...options,
    headers
  };

  try {
    const res = await fetch(url, config);
    const data = await res.json().catch(() => null);

    if (!res.ok) {
      if (
        res.status === 401 &&
        token &&
        !endpoint.startsWith('/auth/login') &&
        !endpoint.startsWith('/auth/register')
      ) {
        localStorage.removeItem('college_venue_token');
        localStorage.removeItem('college_venue_user');
        if (typeof window !== 'undefined') {
          window.dispatchEvent(new CustomEvent('ksit-session-expired'));
        }
      }
      const errorMessage = data?.message || `HTTP Error ${res.status}: ${res.statusText}`;
      const error = new Error(errorMessage);
      error.status = res.status;
      error.data = data;
      throw error;
    }

    return data;
  } catch (err) {
    if (err.name === 'TypeError' && err.message.includes('fetch')) {
      throw new Error('Unable to connect to the backend server. Please ensure Spring Boot is running on port 8080.');
    }
    throw err;
  }
}

export const api = {
  // Authentication & Profile
  login: (credentials) => request('/auth/login', {
    method: 'POST',
    body: JSON.stringify(credentials)
  }),
  register: (userData) => request('/auth/register', {
    method: 'POST',
    body: JSON.stringify(userData)
  }),
  sendRegistrationCode: (payload) => request('/auth/send-registration-code', {
    method: 'POST',
    body: JSON.stringify(payload)
  }),
  verifyRegistrationCode: (payload) => request('/auth/verify-registration-code', {
    method: 'POST',
    body: JSON.stringify(payload)
  }),
  getSystemStatus: () => request('/auth/system-status'),
  bootstrapAdmin: (adminData) => request('/auth/bootstrap-admin', {
    method: 'POST',
    body: JSON.stringify(adminData)
  }),
  getProfile: () => request('/auth/profile'),
  updateProfile: (profileData) => request('/auth/profile', {
    method: 'PUT',
    body: JSON.stringify(profileData)
  }),
  changePassword: (passwordData) => request('/auth/change-password', {
    method: 'PUT',
    body: JSON.stringify(passwordData)
  }),
  sendPasswordChangeCode: () => request('/auth/send-password-change-code', {
    method: 'POST'
  }),
  verifyPasswordChangeCode: (payload) => request('/auth/verify-password-change-code', {
    method: 'POST',
    body: JSON.stringify(payload)
  }),
  sendOnboardingCode: () => request('/auth/onboarding/send-code', {
    method: 'POST'
  }),
  verifyOnboardingCode: (payload) => request('/auth/onboarding/verify-code', {
    method: 'POST',
    body: JSON.stringify(payload)
  }),
  saveOnboardingDraft: (draftData) => request('/auth/onboarding/draft', {
    method: 'PUT',
    body: JSON.stringify(draftData)
  }),
  completeGoogleProfile: (profileData) => request('/auth/complete-profile', {
    method: 'POST',
    body: JSON.stringify(profileData)
  }),
  firebaseSync: (idToken) => request('/auth/firebase-sync', {
    method: 'POST',
    body: JSON.stringify({ idToken })
  }),
  deleteAccount: () => request('/auth/account', {
    method: 'DELETE'
  }),

  // Venues (Auditoriums, Seminar Halls, Conference Halls, Laboratories)
  getVenues: (type = null) => {
    const query = type ? `?type=${type}` : '';
    return request(`/venues${query}`);
  },
  getFeaturedVenues: () => request('/venues/featured'),
  updateFeaturedVenues: (payload) => request('/venues/featured', {
    method: 'PUT',
    body: JSON.stringify(Array.isArray(payload) ? { venueIds: payload } : payload)
  }),
  getAdminVenues: () => request('/venues/admin/all'),
  getVenueById: (id) => request(`/venues/${id}`),
  checkAvailability: (params) => request('/venues/check-availability', {
    method: 'POST',
    body: JSON.stringify(params)
  }),
  createVenue: (venueData) => request('/venues', {
    method: 'POST',
    body: JSON.stringify(venueData)
  }),
  updateVenue: (id, venueData) => request(`/venues/${id}`, {
    method: 'PUT',
    body: JSON.stringify(venueData)
  }),
  toggleActiveVenue: (id) => request(`/venues/${id}/toggle-active`, {
    method: 'PATCH'
  }),
  deleteVenue: (id) => request(`/venues/${id}`, {
    method: 'DELETE'
  }),
  getVenueMedia: (venueId) => request(`/venues/${venueId}/media`),
  addVenueMediaUrl: (venueId, payload) => request(`/venues/${venueId}/media/url`, {
    method: 'POST',
    body: JSON.stringify(payload)
  }),
  uploadVenueMedia: (venueId, formData) => request(`/venues/${venueId}/media/upload`, {
    method: 'POST',
    body: formData
  }),
  updateVenueMedia: (venueId, mediaId, payload) => request(`/venues/${venueId}/media/${mediaId}`, {
    method: 'PUT',
    body: JSON.stringify(payload)
  }),
  setPrimaryVenueMedia: (venueId, mediaId) => request(`/venues/${venueId}/media/${mediaId}/primary`, {
    method: 'PUT'
  }),
  deleteVenueMedia: (venueId, mediaId) => request(`/venues/${venueId}/media/${mediaId}`, {
    method: 'DELETE'
  }),

  // Shared Departments, Clubs, Institutional Cells
  getDepartments: () => request('/departments'),
  getAdminDepartments: () => request('/departments/admin/all'),
  createDepartment: (deptData) => request('/departments', {
    method: 'POST',
    body: JSON.stringify(deptData)
  }),
  updateDepartment: (id, deptData) => request(`/departments/${id}`, {
    method: 'PUT',
    body: JSON.stringify(deptData)
  }),
  toggleActiveDepartment: (id) => request(`/departments/${id}/toggle-active`, {
    method: 'PATCH'
  }),
  deleteDepartment: (id, reassignToId = null) => {
    const query = reassignToId ? `?reassignToId=${encodeURIComponent(reassignToId)}` : '';
    return request(`/departments/${id}${query}`, { method: 'DELETE' });
  },
  reorderDepartments: (orderedIds) => request('/departments/reorder', {
    method: 'PUT',
    body: JSON.stringify({ orderedIds })
  }),

  // Designations
  getDesignations: () => request('/designations'),
  getAdminDesignations: () => request('/designations/admin'),
  createDesignation: (data) => request('/designations', {
    method: 'POST',
    body: JSON.stringify(data)
  }),
  updateDesignation: (id, data) => request(`/designations/${id}`, {
    method: 'PUT',
    body: JSON.stringify(data)
  }),
  toggleActiveDesignation: (id) => request(`/designations/${id}/toggle-active`, {
    method: 'PATCH'
  }),
  deleteDesignation: (id, reassignToId = null) => {
    const query = reassignToId ? `?reassignToId=${encodeURIComponent(reassignToId)}` : '';
    return request(`/designations/${id}${query}`, { method: 'DELETE' });
  },
  reorderDesignations: (orderedIds) => request('/designations/reorder', {
    method: 'PUT',
    body: JSON.stringify({ orderedIds })
  }),

  // Bookings (Faculty & Calendar)
  createBooking: (bookingData) => request('/bookings', {
    method: 'POST',
    body: JSON.stringify(bookingData)
  }),
  getMyBookings: () => request('/bookings/my'),
  getCalendarBookings: (params = {}) => {
    const searchParams = new URLSearchParams();
    if (params.fromDate) searchParams.append('fromDate', params.fromDate);
    if (params.toDate) searchParams.append('toDate', params.toDate);
    if (params.venueId) searchParams.append('venueId', params.venueId);
    if (params.venueType) searchParams.append('venueType', params.venueType);
    if (params.departmentCellId) searchParams.append('departmentCellId', params.departmentCellId);
    if (params.status) searchParams.append('status', params.status);
    const queryString = searchParams.toString();
    return request(`/bookings/calendar${queryString ? `?${queryString}` : ''}`);
  },
  getBookingById: (id) => request(`/bookings/${id}`),
  cancelBooking: (id) => request(`/bookings/${id}/cancel`, {
    method: 'PUT'
  }),
  updateBookingDetails: (id, details) => request(`/bookings/${id}/details`, {
    method: 'PUT',
    body: JSON.stringify(details)
  }),
  submitChangeRequest: (id, payload) => request(`/bookings/${id}/change-requests`, {
    method: 'POST',
    body: JSON.stringify(payload)
  }),
  getBookingChangeRequests: (id) => request(`/bookings/${id}/change-requests`),
  getMyChangeRequests: () => request('/bookings/change-requests/my'),
  getEventHistory: (id) => request(`/bookings/${id}/history`),

  // Notifications
  getNotifications: () => request('/notifications'),
  getUnreadNotificationCount: () => request('/notifications/unread-count'),
  markNotificationAsRead: (id) => request(`/notifications/${id}/read`, {
    method: 'PUT'
  }),
  markAllNotificationsAsRead: () => request('/notifications/read-all', {
    method: 'PUT'
  }),

  // Administrator Oversight & Reporting
  getAdminBookings: () => request('/admin/bookings'),
  reviewBooking: (id, status, rejectionReason = null) => request(`/admin/bookings/${id}/review`, {
    method: 'PUT',
    body: JSON.stringify({ status, rejectionReason })
  }),
  adminCancelBooking: (id, reason = null) => request(`/admin/bookings/${id}/cancel`, {
    method: 'PUT',
    body: reason ? JSON.stringify({ reason }) : undefined
  }),
  getAdminChangeRequests: (status = null) => {
    const q = status ? `?status=${encodeURIComponent(status)}` : '';
    return request(`/admin/change-requests${q}`);
  },
  getAdminAuditLogs: () => request('/admin/audit-logs'),
  reviewChangeRequest: (requestId, status, reviewRemarks = null) => request(`/admin/change-requests/${requestId}/review`, {
    method: 'PUT',
    body: JSON.stringify({ status, reviewRemarks })
  }),
  adminDirectManageBooking: (id, payload) => request(`/admin/bookings/${id}/direct-manage`, {
    method: 'PUT',
    body: JSON.stringify(payload)
  }),
  getAdminStats: () => request('/admin/dashboard/stats'),
  getFacultyList: (query = '') => request(`/admin/faculty${query ? `?query=${encodeURIComponent(query)}` : ''}`),
  getFacultyById: (id) => request(`/admin/faculty/${id}`),
  approveFacultyMember: (id) => request(`/admin/faculty/${id}/approve`, {
    method: 'PUT'
  }),
  rejectFacultyMember: (id, reason = '') => request(`/admin/faculty/${id}/reject`, {
    method: 'PUT',
    body: JSON.stringify({ reason })
  }),
  deleteFacultyMember: (id) => request(`/admin/faculty/${id}`, {
    method: 'DELETE'
  }),
  checkAdminTransferTarget: (email) => request(`/admin/transfer-admin/check-target?email=${encodeURIComponent(email)}`),
  sendAdminTransferCode: () => request('/admin/transfer-admin/send-code', {
    method: 'POST'
  }),
  verifyAdminTransferCode: (payload) => request('/admin/transfer-admin/verify-code', {
    method: 'POST',
    body: JSON.stringify(payload)
  }),
  transferAdminRole: (payload) => request('/admin/transfer-admin', {
    method: 'POST',
    body: JSON.stringify(payload)
  })
};
