import axiosClient from './axiosClient';

// Endpoint thật: /api/reports/* (docs/API.md mục 13) - chỉ ADMIN
const reportApi = {
  getRevenue: async ({ year, groupBy = 'month' } = {}) => {
    const res = await axiosClient.get('/reports/revenue', { params: { groupBy, year } });
    return res.data;
  },
  getWeekdayDistribution: async ({ from, to } = {}) => {
    const res = await axiosClient.get('/reports/weekday-distribution', { params: { from, to } });
    return res.data;
  },
  getTopMovies: async ({ from, to, limit = 10 } = {}) => {
    const res = await axiosClient.get('/reports/top-movies', { params: { from, to, limit } });
    return res.data;
  },
};

export default reportApi;
