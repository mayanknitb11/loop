import { api } from './api.js';

const state = {
  user: JSON.parse(localStorage.getItem('slotbooking_user') || 'null'),
  clinics: [],
  selectedClinic: null,
  slots: [],
  pendingBooking: null,
};

const els = {
  errorBox: document.getElementById('errorBox'),
  infoBox: document.getElementById('infoBox'),
  usernameInput: document.getElementById('usernameInput'),
  loginBtn: document.getElementById('loginBtn'),
  logoutBtn: document.getElementById('logoutBtn'),
  currentUser: document.getElementById('currentUser'),
  loadClinicsBtn: document.getElementById('loadClinicsBtn'),
  clinicsList: document.getElementById('clinicsList'),
  selectedClinicLabel: document.getElementById('selectedClinicLabel'),
  dateInput: document.getElementById('dateInput'),
  loadSlotsBtn: document.getElementById('loadSlotsBtn'),
  slotsList: document.getElementById('slotsList'),
  loadBookingsBtn: document.getElementById('loadBookingsBtn'),
  currentBookings: document.getElementById('currentBookings'),
  pastBookings: document.getElementById('pastBookings'),
  paymentIdle: document.getElementById('paymentIdle'),
  paymentBox: document.getElementById('paymentBox'),
  paymentBookingRef: document.getElementById('paymentBookingRef'),
  paymentSlotInfo: document.getElementById('paymentSlotInfo'),
  paymentHoldInfo: document.getElementById('paymentHoldInfo'),
  paySuccessBtn: document.getElementById('paySuccessBtn'),
  payFailBtn: document.getElementById('payFailBtn'),
};

function showError(message) {
  els.errorBox.textContent = message;
  els.errorBox.classList.remove('hidden');
  els.infoBox.classList.add('hidden');
  console.error('UI error:', message);
}

function showInfo(message) {
  els.infoBox.textContent = message;
  els.infoBox.classList.remove('hidden');
  els.errorBox.classList.add('hidden');
}

function clearMessages() {
  els.errorBox.classList.add('hidden');
  els.infoBox.classList.add('hidden');
  els.errorBox.textContent = '';
  els.infoBox.textContent = '';
}

function setUser(user) {
  state.user = user;
  if (user) {
    localStorage.setItem('slotbooking_user', JSON.stringify(user));
    els.currentUser.textContent = `Logged in as: ${user.userName} (id: ${user.id})`;
    els.usernameInput.value = user.userName;
  } else {
    localStorage.removeItem('slotbooking_user');
    els.currentUser.textContent = 'Not logged in.';
  }
}

function formatTime(t) {
  if (!t) return '';
  return t.slice(0, 5);
}

function ensureLoggedIn() {
  if (!state.user) throw new Error('Please login first (enter username).');
  return state.user;
}

function showPayment(booking) {
  state.pendingBooking = booking;
  els.paymentIdle.classList.add('hidden');
  els.paymentBox.classList.remove('hidden');
  els.paymentBookingRef.textContent = `Booking Ref: ${booking.bookingRef} (status: ${booking.status})`;
  els.paymentSlotInfo.textContent = `Clinic: ${booking.clinicName} | Slot: ${booking.slotDate} ${formatTime(booking.startTime)} - ${formatTime(booking.endTime)}`;
  els.paymentHoldInfo.textContent = booking.holdExpiresAt
    ? `Hold expires at: ${booking.holdExpiresAt} (Redis TTL lock active)`
    : 'Hold active (Redis TTL lock active)';
}

function hidePayment() {
  state.pendingBooking = null;
  els.paymentIdle.classList.remove('hidden');
  els.paymentBox.classList.add('hidden');
  els.paymentBookingRef.textContent = '';
  els.paymentSlotInfo.textContent = '';
  els.paymentHoldInfo.textContent = '';
}

async function handleLogin() {
  clearMessages();
  const userName = els.usernameInput.value.trim();
  if (!userName) return showError('Please enter a username.');
  try {
    const user = await api.login(userName);
    setUser(user);
    showInfo(`Logged in as ${user.userName}`);
    await loadBookings();
  } catch (err) {
    showError(err.message);
  }
}

function handleLogout() {
  clearMessages();
  setUser(null);
  state.selectedClinic = null;
  state.slots = [];
  hidePayment();
  els.clinicsList.innerHTML = '';
  els.slotsList.innerHTML = '';
  els.currentBookings.innerHTML = '';
  els.pastBookings.innerHTML = '';
  els.selectedClinicLabel.textContent = 'No clinic selected.';
  showInfo('Switched user. Enter a new username to login.');
}

async function loadClinics() {
  clearMessages();
  try {
    const clinics = await api.getClinics();
    state.clinics = clinics;
    renderClinics();
    showInfo(`Loaded ${clinics.length} clinic(s).`);
  } catch (err) {
    showError(err.message);
  }
}

function renderClinics() {
  els.clinicsList.innerHTML = '';
  if (!state.clinics.length) {
    els.clinicsList.innerHTML = '<div class="muted">No clinics found. Seed data may be missing.</div>';
    return;
  }
  state.clinics.forEach((clinic) => {
    const div = document.createElement('div');
    div.className = 'item' + (state.selectedClinic && state.selectedClinic.id === clinic.id ? ' selected' : '');
    div.innerHTML = `
      <div><strong>${clinic.name}</strong> <span class="small">(${clinic.city || ''})</span></div>
      <div class="small">${clinic.addressLine1 || ''} ${clinic.phone ? ' | ' + clinic.phone : ''}</div>
      <div style="margin-top:8px;"><button data-id="${clinic.id}">Select Clinic</button></div>
    `;
    div.querySelector('button').addEventListener('click', () => selectClinic(clinic));
    els.clinicsList.appendChild(div);
  });
}

function selectClinic(clinic) {
  state.selectedClinic = clinic;
  els.selectedClinicLabel.textContent = `Selected clinic: ${clinic.name} (ID: ${clinic.id})`;
  renderClinics();
  clearMessages();
  showInfo(`Selected clinic: ${clinic.name}. Now choose a date and load slots.`);
}

async function loadSlots() {
  clearMessages();
  try {
    if (!state.selectedClinic) throw new Error('Please select a clinic first.');
    const date = els.dateInput.value;
    if (!date) throw new Error('Please select a date.');
    const slots = await api.getSlots(state.selectedClinic.id, date);
    state.slots = slots;
    renderSlots();
    showInfo(`Loaded ${slots.length} slot(s) for ${state.selectedClinic.name} on ${date}.`);
  } catch (err) {
    showError(err.message);
  }
}

async function loadSlotsSilently() {
  if (!state.selectedClinic || !els.dateInput.value) return;
  state.slots = await api.getSlots(state.selectedClinic.id, els.dateInput.value);
  renderSlots();
}

function renderSlots() {
  els.slotsList.innerHTML = '';
  if (!state.slots.length) {
    els.slotsList.innerHTML = '<div class="muted">No slots found for this date.</div>';
    return;
  }
  state.slots.forEach((slot) => {
    const div = document.createElement('div');
    div.className = `slot ${slot.status}`;
    const isOpen = slot.status === 'OPEN';
    let label = 'Booked';
    if (slot.status === 'OPEN') label = 'Proceed to Payment';
    if (slot.status === 'HELD') label = 'Held (payment in progress)';
    div.innerHTML = `
      <div class="time">${formatTime(slot.startTime)} - ${formatTime(slot.endTime)}</div>
      <div class="status">Status: ${slot.status}</div>
      <button ${isOpen ? '' : 'disabled'}>${label}</button>
    `;
    const btn = div.querySelector('button');
    if (isOpen) {
      btn.addEventListener('click', () => initiateBooking(slot));
    }
    els.slotsList.appendChild(div);
  });
}

async function initiateBooking(slot) {
  clearMessages();
  try {
    const user = ensureLoggedIn();
    if (!state.selectedClinic) throw new Error('Please select a clinic first.');
    if (state.pendingBooking) {
      throw new Error('Complete or fail the current pending payment before starting another booking.');
    }
    const payload = { userId: user.id, clinicId: state.selectedClinic.id, slotId: slot.id };
    console.log('Initiate booking payload', payload);
    const booking = await api.initiateBooking(payload);
    showPayment(booking);
    showInfo(`Slot held for payment. Booking ref: ${booking.bookingRef}. Complete mock payment.`);
    await loadSlotsSilently();
  } catch (err) {
    showError(err.message);
    try { await loadSlotsSilently(); } catch (_) {}
  }
}

async function handlePayment(paymentStatus) {
  clearMessages();
  try {
    const user = ensureLoggedIn();
    if (!state.pendingBooking) throw new Error('No pending booking/payment found.');
    const booking = state.pendingBooking;
    const result = await api.confirmPayment(booking.id, { userId: user.id, paymentStatus });
    hidePayment();
    if (paymentStatus === 'SUCCESS') {
      showInfo(`Payment SUCCESS. Booking confirmed: ${result.bookingRef}`);
    } else {
      showInfo(`Payment FAILED. Booking marked as FAILED and slot released: ${result.bookingRef}`);
    }
    await loadSlotsSilently();
    await loadBookings();
  } catch (err) {
    showError(err.message);
    // If hold expired, clear pending UI
    if (err.message.toLowerCase().includes('expired') || err.message.toLowerCase().includes('no longer active')) {
      hidePayment();
    }
    try { await loadSlotsSilently(); } catch (_) {}
    try { await loadBookings(); } catch (_) {}
  }
}

async function loadBookings() {
  clearMessages();
  try {
    const user = ensureLoggedIn();
    const data = await api.myBookings(user.id);
    renderBookings(data.current || [], data.past || []);
    showInfo(`Loaded bookings (current: ${(data.current || []).length}, past: ${(data.past || []).length}).`);
  } catch (err) {
    if (err.message.includes('Please login first')) {
      els.currentBookings.innerHTML = '<div class="muted">Login to see bookings.</div>';
      els.pastBookings.innerHTML = '';
      return;
    }
    showError(err.message);
  }
}

function renderBookings(current, past) {
  els.currentBookings.innerHTML = '';
  els.pastBookings.innerHTML = '';

  if (!current.length) {
    els.currentBookings.innerHTML = '<div class="muted">No current bookings.</div>';
  } else {
    current.forEach((b) => els.currentBookings.appendChild(bookingItem(b, true)));
  }

  if (!past.length) {
    els.pastBookings.innerHTML = '<div class="muted">No past bookings.</div>';
  } else {
    past.forEach((b) => els.pastBookings.appendChild(bookingItem(b, false)));
  }
}

function bookingItem(b, allowCancel) {
  const div = document.createElement('div');
  div.className = 'item';
  const canCancel = allowCancel && b.status === 'CONFIRMED';
  div.innerHTML = `
    <div><strong>${b.clinicName}</strong> <span class="badge ${b.status}">${b.status}</span></div>
    <div class="small">Ref: ${b.bookingRef}</div>
    <div class="small">Date: ${b.slotDate} | Time: ${formatTime(b.startTime)} - ${formatTime(b.endTime)}</div>
    ${canCancel ? '<div style="margin-top:8px;"><button class="danger">Cancel</button></div>' : ''}
  `;
  if (canCancel) {
    div.querySelector('button').addEventListener('click', () => cancelBooking(b));
  }
  return div;
}

async function cancelBooking(booking) {
  clearMessages();
  try {
    const user = ensureLoggedIn();
    const ok = confirm(`Cancel booking ${booking.bookingRef}?`);
    if (!ok) return;
    const updated = await api.cancelBooking(booking.id, user.id);
    showInfo(`Booking cancelled: ${updated.bookingRef}`);
    await loadBookings();
    if (state.selectedClinic && els.dateInput.value) {
      await loadSlotsSilently();
    }
  } catch (err) {
    showError(err.message);
  }
}

function setDefaultDate() {
  const d = new Date();
  d.setDate(d.getDate() + 1); // tomorrow by default (today slots may be past)
  const yyyy = d.getFullYear();
  const mm = String(d.getMonth() + 1).padStart(2, '0');
  const dd = String(d.getDate()).padStart(2, '0');
  els.dateInput.value = `${yyyy}-${mm}-${dd}`;
}

function init() {
  setDefaultDate();
  setUser(state.user);
  els.loginBtn.addEventListener('click', handleLogin);
  els.logoutBtn.addEventListener('click', handleLogout);
  els.loadClinicsBtn.addEventListener('click', loadClinics);
  els.loadSlotsBtn.addEventListener('click', loadSlots);
  els.loadBookingsBtn.addEventListener('click', loadBookings);
  els.paySuccessBtn.addEventListener('click', () => handlePayment('SUCCESS'));
  els.payFailBtn.addEventListener('click', () => handlePayment('FAIL'));

  loadClinics().then(() => {
    if (state.user) loadBookings();
  });
}

init();
