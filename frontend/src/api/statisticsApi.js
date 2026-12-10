import client from './client.js';

export const getBillingStats = (year, month) =>
    client.get('/api/statistics/billing', { params: { year, month } }).then(r => r.data);

export const getContributionStats = () =>
    client.get('/api/statistics/contributions').then(r => r.data);

export const getContributionStatById = (id) =>
    client.get(`/api/statistics/contributions/${id}`).then(r => r.data);
