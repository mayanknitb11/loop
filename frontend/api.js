// api.js — all backend calls live here
const BASE_URL = 'http://localhost:8080/api/v1';

async function request(path, options = {}) {
  const res = await fetch(`${BASE_URL}${path}`, {
    headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
    ...options,
  });

  const text = await res.text();
  let body;
  try {
    body = text ? JSON.parse(text) : {};
  } catch (e) {
    console.error('Non-JSON response', path, text);
    throw new Error(`Invalid response from server: ${res.status}`);
  }

  console.log(options.method || 'GET', path, body);

  if (!res.ok || body.success === false) {
    const message = body && body.error ? body.error : `Request failed: ${res.status}`;
    throw new Error(message);
  }
  return body.data;
}

export const api = {
  login: (userName) =>
    request('/users/login', {
      method: 'POST',
      body: JSON.stringify({ userName }),
    }),

  getClinics: () => request('/clinics'),

  getSlots: (clinicId, date) =>
    request(`/clinics/${clinicId}/slots?date=${encodeURIComponent(date)}`),

  initiateBooking: ({ userId, clinicId, slotId }) =>
    request('/bookings/initiate', {
      method: 'POST',
      body: JSON.stringify({ userId, clinicId, slotId }),
    }),

  confirmPayment: (bookingId, { userId, paymentStatus }) =>
    request(`/bookings/${bookingId}/payment`, {
      method: 'POST',
      body: JSON.stringify({ userId, paymentStatus }),
    }),

  myBookings: (userId) =>
    request(`/bookings/my?userId=${encodeURIComponent(userId)}`),

  cancelBooking: (bookingId, userId) =>
    request(`/bookings/${bookingId}/cancel`, {
      method: 'POST',
      body: JSON.stringify({ userId }),
    }),
};
