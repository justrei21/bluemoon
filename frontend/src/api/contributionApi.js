import client from './client.js';

export const listContributionTypes = () =>
    client.get('/api/contribution-types').then(r => r.data);

export const createContributionType = (payload) =>
    client.post('/api/contribution-types', payload).then(r => r.data);

export const updateContributionType = (id, payload) =>
    client.put(`/api/contribution-types/${id}`, payload).then(r => r.data);

export const deactivateContributionType = (id) =>
    client.delete(`/api/contribution-types/${id}`).then(r => r.data);

export const listContributions = (status) =>
    client.get('/api/contributions', { params: status ? { status } : {} }).then(r => r.data);

export const getContribution = (id) =>
    client.get(`/api/contributions/${id}`).then(r => r.data);

export const createContribution = (payload) =>
    client.post('/api/contributions', payload).then(r => r.data);

export const closeContribution = (id) =>
    client.post(`/api/contributions/${id}/close`).then(r => r.data);

export const cancelContribution = (id) =>
    client.post(`/api/contributions/${id}/cancel`).then(r => r.data);

export const listContributionRecords = (id) =>
    client.get(`/api/contributions/${id}/records`).then(r => r.data);

export const recordContributionPayment = (id, payload) =>
    client.post(`/api/contributions/${id}/record-payment`, payload).then(r => r.data);
