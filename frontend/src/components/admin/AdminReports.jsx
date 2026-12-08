import React, { useEffect, useMemo, useState, useCallback } from 'react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Legend,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import {
  BarChart3,
  CalendarDays,
  Film,
  Flame,
  Loader2,
  RefreshCw,
  Ticket,
  Wallet,
  ReceiptText,
} from 'lucide-react';
import reportApi from '../../api/reportApi';

const formatVnd = (n) => `${Number(n || 0).toLocaleString('vi-VN')} đ`;

const formatAxisMoney = (n) => {
  const v = Number(n || 0);
  if (v >= 1_000_000_000) return `${(v / 1_000_000_000).toFixed(1).replace('.0', '')} tỷ`;
  if (v >= 1_000_000) return `${(v / 1_000_000).toFixed(1).replace('.0', '')} tr`;
  if (v >= 1_000) return `${Math.round(v / 1_000)}k`;
  return String(v);
};

// Các thành phần doanh thu (vé / bắp / nước / combo / khác)
const REVENUE_PARTS = [
  { key: 'ticketRevenue', label: 'Vé', color: '#e50914' },
  { key: 'popcornRevenue', label: 'Bắp', color: '#f59e0b' },
  { key: 'drinkRevenue', label: 'Nước', color: '#38bdf8' },
  { key: 'comboRevenue', label: 'Combo', color: '#a855f7' },
  { key: 'otherFoodRevenue', label: 'Món khác', color: '#10b981' },
];

const TOOLTIP_STYLE = {
  backgroundColor: '#18181b',
  border: '1px solid #3f3f46',
  borderRadius: 12,
  color: '#fff',
  fontSize: 12,
};

const RevenueTooltip = ({ active, payload, label }) => {
  if (!active || !payload || payload.length === 0) return null;
  const row = payload[0].payload;
  return (
    <div style={TOOLTIP_STYLE} className="p-3 space-y-1">
      <p className="font-bold text-white">{label}</p>
      {REVENUE_PARTS.map((p) => (
        <p key={p.key} className="flex justify-between gap-6">
          <span style={{ color: p.color }}>{p.label}</span>
          <span>{formatVnd(row[p.key])}</span>
        </p>
      ))}
      {row.discountTotal > 0 && (
        <p className="flex justify-between gap-6 text-zinc-400">
          <span>Giảm giá</span>
          <span>-{formatVnd(row.discountTotal)}</span>
        </p>
      )}
      <p className="flex justify-between gap-6 pt-1 border-t border-zinc-700 font-bold">
        <span>Thực thu</span>
        <span>{formatVnd(row.totalRevenue)}</span>
      </p>
      <p className="text-zinc-400">
        {row.ticketCount} vé · {row.bookingCount} đơn
      </p>
    </div>
  );
};

const WeekdayTooltip = ({ active, payload }) => {
  if (!active || !payload || payload.length === 0) return null;
  const row = payload[0].payload;
  return (
    <div style={TOOLTIP_STYLE} className="p-3 space-y-1">
      <p className="font-bold text-white">{row.label}</p>
      <p>{row.ticketCount} vé ({row.percent}%)</p>
      <p className="text-zinc-400">{row.bookingCount} đơn</p>
    </div>
  );
};

const SectionCard = ({ title, icon: Icon, subtitle, children }) => (
  <section className="bg-zinc-900/60 border border-zinc-800 rounded-2xl p-4 sm:p-6 space-y-4">
    <div>
      <h3 className="text-base sm:text-lg font-bold text-white flex items-center gap-2">
        <Icon className="w-5 h-5 text-rose-500" />
        {title}
      </h3>
      {subtitle && <p className="text-xs text-zinc-400 mt-1">{subtitle}</p>}
    </div>
    {children}
  </section>
);

const StatCard = ({ icon: Icon, label, value }) => (
  <div className="bg-zinc-900/60 border border-zinc-800 rounded-2xl p-4 flex items-center gap-3">
    <div className="w-11 h-11 rounded-xl bg-rose-500/10 border border-rose-500/20 text-rose-400 flex items-center justify-center flex-shrink-0">
      <Icon className="w-5 h-5" />
    </div>
    <div className="min-w-0">
      <p className="text-[11px] text-zinc-500">{label}</p>
      <p className="text-base sm:text-lg font-extrabold text-white truncate">{value}</p>
    </div>
  </div>
);

const AdminReports = () => {
  const currentYear = new Date().getFullYear();
  const [year, setYear] = useState(currentYear);
  const [revenue, setRevenue] = useState(null);
  const [weekday, setWeekday] = useState(null);
  const [topMovies, setTopMovies] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const yearOptions = useMemo(() => {
    const list = [];
    for (let y = currentYear + 1; y >= currentYear - 4; y--) list.push(y);
    return list;
  }, [currentYear]);

  const loadData = useCallback(async () => {
    try {
      setLoading(true);
      setError('');
      const range = { from: `${year}-01-01`, to: `${year}-12-31` };
      const [rev, wd, top] = await Promise.all([
        reportApi.getRevenue({ year }),
        reportApi.getWeekdayDistribution(range),
        reportApi.getTopMovies({ ...range, limit: 10 }),
      ]);
      setRevenue(rev);
      setWeekday(wd);
      setTopMovies(Array.isArray(top) ? top : []);
    } catch (err) {
      console.error('Lỗi khi tải thống kê:', err);
      setError(err.response?.data?.message || 'Không thể tải số liệu thống kê. Vui lòng thử lại.');
    } finally {
      setLoading(false);
    }
  }, [year]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const monthlyData = useMemo(
    () => (revenue?.items || []).map((it) => ({ ...it, label: `T${it.month}` })),
    [revenue]
  );

  const maxWeekdayTickets = useMemo(
    () => Math.max(0, ...(weekday?.items || []).map((i) => i.ticketCount)),
    [weekday]
  );

  const maxMovieTickets = topMovies.length > 0 ? topMovies[0].ticketCount : 0;
  const totals = revenue?.totals;

  return (
    <div className="space-y-6">
      {/* Header + chọn năm */}
      <div className="pb-4 border-b border-zinc-800 flex flex-col sm:flex-row sm:items-end sm:justify-between gap-3">
        <div>
          <h2 className="text-xl sm:text-2xl font-bold text-white flex items-center gap-2">
            <BarChart3 className="w-6 h-6 text-rose-500" />
            Thống kê & Báo cáo Doanh thu
          </h2>
          <p className="text-xs sm:text-sm text-zinc-400 mt-1">
            Chỉ tính các đơn đã thanh toán (PAID). Doanh thu tính theo ngày thanh toán.
          </p>
        </div>
        <div className="flex items-center gap-2">
          <label htmlFor="report-year" className="text-xs text-zinc-400">Năm</label>
          <select
            id="report-year"
            value={year}
            onChange={(e) => setYear(Number(e.target.value))}
            className="bg-zinc-900 border border-zinc-700 text-white text-sm rounded-lg px-3 py-2 cursor-pointer"
          >
            {yearOptions.map((y) => (
              <option key={y} value={y}>{y}</option>
            ))}
          </select>
          <button
            type="button"
            onClick={loadData}
            disabled={loading}
            className="inline-flex items-center gap-1.5 bg-zinc-800 hover:bg-zinc-700 disabled:opacity-60 text-zinc-200 text-sm px-3 py-2 rounded-lg border border-zinc-700 cursor-pointer"
          >
            <RefreshCw className={`w-4 h-4 ${loading ? 'animate-spin' : ''}`} />
            Làm mới
          </button>
        </div>
      </div>

      {error && (
        <div role="alert" className="px-4 py-3 rounded-xl bg-red-950/40 border border-red-500/40 text-red-300 text-sm">
          {error}
        </div>
      )}

      {loading && !revenue ? (
        <div className="py-20 flex flex-col items-center justify-center text-zinc-400 gap-3">
          <Loader2 className="w-8 h-8 animate-spin text-rose-500" />
          <span className="text-sm">Đang tổng hợp số liệu...</span>
        </div>
      ) : (
        revenue && (
          <>
            {/* KPI */}
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
              <StatCard icon={Wallet} label={`Tổng doanh thu năm ${revenue.year}`} value={formatVnd(totals.totalRevenue)} />
              <StatCard icon={Ticket} label="Số vé đã bán" value={Number(totals.ticketCount).toLocaleString('vi-VN')} />
              <StatCard icon={ReceiptText} label="Số đơn đã thanh toán" value={Number(totals.bookingCount).toLocaleString('vi-VN')} />
            </div>

            {/* Doanh thu theo tháng */}
            <SectionCard
              title={`Doanh thu theo tháng - ${revenue.year}`}
              icon={BarChart3}
              subtitle="Mỗi cột là tổng doanh thu của tháng, chia màu theo vé / bắp / nước / combo (chưa trừ giảm giá)."
            >
              <div className="h-72 sm:h-80 w-full">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={monthlyData} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#27272a" />
                    <XAxis dataKey="label" stroke="#a1a1aa" fontSize={12} />
                    <YAxis stroke="#a1a1aa" fontSize={12} tickFormatter={formatAxisMoney} width={52} />
                    <Tooltip content={<RevenueTooltip />} cursor={{ fill: 'rgba(255,255,255,0.05)' }} />
                    <Legend wrapperStyle={{ fontSize: 12 }} />
                    {REVENUE_PARTS.map((p) => (
                      <Bar key={p.key} dataKey={p.key} name={p.label} stackId="rev" fill={p.color} />
                    ))}
                  </BarChart>
                </ResponsiveContainer>
              </div>

              {/* Ghi chú: bắp / vé / nước bao nhiêu */}
              <div className="grid grid-cols-2 md:grid-cols-4 gap-3 pt-2">
                {REVENUE_PARTS.map((p) => (
                  <div key={p.key} className="p-3 rounded-xl bg-zinc-800/40 border border-zinc-800">
                    <span className="flex items-center gap-2 text-[11px] text-zinc-400">
                      <span className="w-2.5 h-2.5 rounded-sm" style={{ backgroundColor: p.color }} />
                      {p.label}
                    </span>
                    <span className="text-sm font-bold text-white">{formatVnd(totals[p.key])}</span>
                  </div>
                ))}
                <div className="p-3 rounded-xl bg-zinc-800/40 border border-zinc-800">
                  <span className="text-[11px] text-zinc-400 block">Giảm giá (khuyến mãi)</span>
                  <span className="text-sm font-bold text-zinc-300">-{formatVnd(totals.discountTotal)}</span>
                </div>
                <div className="p-3 rounded-xl bg-rose-500/10 border border-rose-500/30 col-span-2 md:col-span-3">
                  <span className="text-[11px] text-rose-300 block">Thực thu (đã trừ giảm giá)</span>
                  <span className="text-base font-extrabold text-white">{formatVnd(totals.totalRevenue)}</span>
                </div>
              </div>

              {/* Bảng chi tiết từng tháng */}
              <div className="overflow-x-auto rounded-xl border border-zinc-800">
                <table className="w-full text-xs sm:text-sm text-left">
                  <thead className="bg-zinc-900 text-zinc-400">
                    <tr>
                      <th className="px-3 py-2 font-semibold">Tháng</th>
                      {REVENUE_PARTS.map((p) => (
                        <th key={p.key} className="px-3 py-2 font-semibold text-right">{p.label}</th>
                      ))}
                      <th className="px-3 py-2 font-semibold text-right">Giảm giá</th>
                      <th className="px-3 py-2 font-semibold text-right">Thực thu</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-zinc-800 text-zinc-200">
                    {revenue.items.map((it) => (
                      <tr key={it.month} className="hover:bg-zinc-800/30">
                        <td className="px-3 py-2 font-semibold">Tháng {it.month}</td>
                        {REVENUE_PARTS.map((p) => (
                          <td key={p.key} className="px-3 py-2 text-right whitespace-nowrap">{formatVnd(it[p.key])}</td>
                        ))}
                        <td className="px-3 py-2 text-right whitespace-nowrap text-zinc-400">-{formatVnd(it.discountTotal)}</td>
                        <td className="px-3 py-2 text-right whitespace-nowrap font-bold text-white">{formatVnd(it.totalRevenue)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </SectionCard>

            {/* Ngày xem phim nhiều nhất */}
            <SectionCard
              title="Người dùng xem phim nhiều nhất vào ngày nào?"
              icon={CalendarDays}
              subtitle={`Số vé đã đặt theo thứ trong tuần của ngày chiếu, năm ${revenue.year}. Cột đỏ là ngày đông nhất.`}
            >
              {weekday && weekday.totalTickets > 0 ? (
                <div className="h-64 sm:h-72 w-full">
                  <ResponsiveContainer width="100%" height="100%">
                    <BarChart data={weekday.items} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
                      <CartesianGrid strokeDasharray="3 3" stroke="#27272a" />
                      <XAxis dataKey="label" stroke="#a1a1aa" fontSize={12} />
                      <YAxis stroke="#a1a1aa" fontSize={12} allowDecimals={false} width={40} />
                      <Tooltip content={<WeekdayTooltip />} cursor={{ fill: 'rgba(255,255,255,0.05)' }} />
                      <Bar
                        dataKey="ticketCount"
                        name="Số vé"
                        radius={[6, 6, 0, 0]}
                        label={{
                          position: 'top',
                          fill: '#d4d4d8',
                          fontSize: 11,
                          formatter: (v) => (v > 0 ? v : ''),
                        }}
                      >
                        {weekday.items.map((it) => (
                          <Cell
                            key={it.dayOfWeek}
                            fill={it.ticketCount === maxWeekdayTickets && it.ticketCount > 0 ? '#e50914' : '#52525b'}
                          />
                        ))}
                      </Bar>
                    </BarChart>
                  </ResponsiveContainer>
                </div>
              ) : (
                <p className="text-sm text-zinc-500 py-8 text-center">Chưa có vé đã bán trong năm {revenue.year}.</p>
              )}

              {weekday && weekday.totalTickets > 0 && (
                <div className="grid grid-cols-2 sm:grid-cols-4 lg:grid-cols-7 gap-2">
                  {weekday.items.map((it) => (
                    <div key={it.dayOfWeek} className="p-2.5 rounded-xl bg-zinc-800/40 border border-zinc-800 text-center">
                      <span className="text-[11px] text-zinc-400 block">{it.label}</span>
                      <span className="text-sm font-extrabold text-white">{it.percent}%</span>
                    </div>
                  ))}
                </div>
              )}
            </SectionCard>

            {/* Phim hot */}
            <SectionCard
              title="Phim hot được nhiều người xem"
              icon={Flame}
              subtitle={`Top 10 phim có nhiều vé bán ra nhất năm ${revenue.year} (theo ngày chiếu).`}
            >
              {topMovies.length === 0 ? (
                <p className="text-sm text-zinc-500 py-8 text-center">Chưa có dữ liệu vé bán ra.</p>
              ) : (
                <ol className="space-y-3">
                  {topMovies.map((m, idx) => {
                    const pct = maxMovieTickets > 0 ? Math.round((m.ticketCount / maxMovieTickets) * 100) : 0;
                    return (
                      <li key={m.movieId} className="flex items-center gap-3">
                        <span
                          className={`w-7 h-7 rounded-full flex items-center justify-center text-xs font-black flex-shrink-0 ${
                            idx === 0 ? 'bg-[#e50914] text-white' : 'bg-zinc-800 text-zinc-300'
                          }`}
                        >
                          {idx + 1}
                        </span>
                        {m.posterUrl ? (
                          <img src={m.posterUrl} alt={m.title} className="w-9 h-12 object-cover rounded-md flex-shrink-0" />
                        ) : (
                          <div className="w-9 h-12 rounded-md bg-zinc-800 flex items-center justify-center flex-shrink-0">
                            <Film className="w-4 h-4 text-zinc-600" />
                          </div>
                        )}
                        <div className="flex-1 min-w-0">
                          <div className="flex items-center justify-between gap-3">
                            <p className="text-sm font-bold text-white truncate">{m.title}</p>
                            <p className="text-xs text-zinc-300 whitespace-nowrap">
                              <span className="font-bold text-white">{m.ticketCount}</span> vé · {m.bookingCount} đơn
                            </p>
                          </div>
                          <div className="h-2 mt-1.5 rounded-full bg-zinc-800 overflow-hidden">
                            <div
                              className={`h-full rounded-full ${idx === 0 ? 'bg-[#e50914]' : 'bg-zinc-500'}`}
                              style={{ width: `${pct}%` }}
                            />
                          </div>
                          <p className="text-[11px] text-zinc-500 mt-1">Tiền vé: {formatVnd(m.ticketRevenue)}</p>
                        </div>
                      </li>
                    );
                  })}
                </ol>
              )}
            </SectionCard>
          </>
        )
      )}
    </div>
  );
};

export default AdminReports;
