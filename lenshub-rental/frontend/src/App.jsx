import { useEffect, useState } from "react";
import {
  createRental,
  extendRental,
  fetchDevices,
  fetchHealth,
  fetchRentalDetail,
  fetchRentals,
  fetchReturnReport,
  pickUpRental,
  returnRental,
} from "./api/rentalsApi";

const INITIAL_FORM = {
  deviceId: "1",
  customerName: "",
  startDate: "2026-12-24",
  endDate: "2026-12-25",
};

const STATUS_LABELS = {
  RESERVED: "Đã đặt",
  PICKED_UP: "Đang thuê",
  RETURNED: "Đã trả",
  CANCELLED: "Đã huỷ",
};

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;

export default function App() {
  const [today, setToday] = useState("...");
  const [devices, setDevices] = useState([]);
  const [rentals, setRentals] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [filters, setFilters] = useState({ status: "", category: "", date: "" });
  const [banner, setBanner] = useState(null);
  const [extendTarget, setExtendTarget] = useState(null);
  const [newEndDate, setNewEndDate] = useState("");
  const [historyData, setHistoryData] = useState(null);
  const [returnTarget, setReturnTarget] = useState(null);
  const [damageFeeInput, setDamageFeeInput] = useState("0");
  const [reportRange, setReportRange] = useState({ from: "2026-12-01", to: "2026-12-21" });
  const [reportData, setReportData] = useState(null);

  async function refreshList(nextFilters = filters) {
    try {
      const [healthData, rentalsData] = await Promise.all([fetchHealth(), fetchRentals(nextFilters)]);
      setToday(healthData.today);
      setRentals(rentalsData.rentals);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    refreshList();
    fetchDevices()
      .then((data) => setDevices(data.devices))
      .catch((err) => setBanner({ type: "err", text: err.message }));
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const data = await createRental({ ...form, deviceId: Number(form.deviceId) });
      setBanner({ type: "ok", text: `Đã tạo đơn #${data.rental.id}` });
      setForm(INITIAL_FORM);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function changeFilter(field, value) {
    const next = { ...filters, [field]: value };
    setFilters(next);
    refreshList(next);
  }

  async function handlePickUp(id) {
    try {
      await pickUpRental(id);
      setBanner({ type: "ok", text: `Đã nhận máy cho đơn #${id}` });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function openExtendForm(rental) {
    setExtendTarget(rental);
    setNewEndDate(rental.endDate);
  }

  async function handleExtendSubmit(event) {
    event.preventDefault();
    if (!extendTarget) return;
    try {
      const data = await extendRental(extendTarget.id, newEndDate);
      setBanner({
        type: "ok",
        text: `Đã gia hạn đơn #${extendTarget.id} đến ${data.rental.endDate} (phí lần này: ${money(data.fee)})`,
      });
      setHistoryData({ rental: data.rental, history: data.history });
      setExtendTarget(null);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleShowHistory(id) {
    try {
      const data = await fetchRentalDetail(id);
      setHistoryData(data);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function openReturnForm(rental) {
    setReturnTarget(rental);
    setDamageFeeInput("0");
  }

  async function handleReturnSubmit(event) {
    event.preventDefault();
    if (!returnTarget) return;
    try {
      const trimmed = damageFeeInput.trim();
      const payload = trimmed === ""
        ? {}
        : { damageFee: /^-?\d+$/.test(trimmed) ? Number(trimmed) : trimmed };
      const data = await returnRental(returnTarget.id, payload);
      const r = data.rental;
      setBanner({
        type: "ok",
        text: `Đã trả đơn #${r.id} · Phí trễ: ${money(r.lateFee)} · Phí hư hỏng: ${money(r.damageFee)} · Hoàn cọc: ${money(r.refundAmount)} · Thu thêm: ${money(r.extraCharge)}`,
      });
      setReturnTarget(null);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleLoadReport(event) {
    event.preventDefault();
    try {
      const data = await fetchReturnReport(reportRange.from, reportRange.to);
      setReportData(data);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  return (
    <div>
      <h1>LensHub</h1>
      <div className="meta">Quản lý thuê thiết bị chụp ảnh · Ngày hệ thống: {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo đơn thuê</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select value={form.deviceId} onChange={(e) => setForm({ ...form, deviceId: e.target.value })}>
            {devices.map((device) => (
              <option key={device.id} value={device.id}>
                {device.name} ({money(device.dailyRate)}/ngày)
              </option>
            ))}
          </select>
          <input
            placeholder="Tên khách"
            value={form.customerName}
            onChange={(e) => setForm({ ...form, customerName: e.target.value })}
          />
          <span />
          <label>
            Từ ngày <input type="date" value={form.startDate} onChange={(e) => setForm({ ...form, startDate: e.target.value })} />
          </label>
          <label>
            Đến ngày <input type="date" value={form.endDate} onChange={(e) => setForm({ ...form, endDate: e.target.value })} />
          </label>
          <button type="submit">Tạo đơn</button>
        </form>
      </div>

      <div className="card">
        <div className="filter-row">
          <select value={filters.status} onChange={(e) => changeFilter("status", e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
          <select value={filters.category} onChange={(e) => changeFilter("category", e.target.value)}>
            <option value="">Tất cả loại</option>
            <option value="CAMERA">CAMERA</option>
            <option value="LENS">LENS</option>
          </select>
          <label>
            Đang thuê vào ngày <input type="date" value={filters.date} onChange={(e) => changeFilter("date", e.target.value)} />
          </label>
        </div>
        <table>
          <thead>
            <tr>
              <th>ID</th><th>Thiết bị</th><th>Khách</th><th>Thời gian</th><th>Tiền thuê</th><th>Cọc</th><th>Gia hạn</th><th>Trạng thái</th><th>Quyết toán</th><th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {rentals.map((rental) => (
              <tr key={rental.id}>
                <td>{rental.id}</td>
                <td>{rental.device?.name} ({rental.device?.category})</td>
                <td>{rental.customerName}</td>
                <td>{rental.startDate} → {rental.endDate}</td>
                <td>{money(rental.rentalFee + rental.extensionFee)}</td>
                <td>{money(rental.deposit)}</td>
                <td>{rental.extensionCount}/2 ({money(rental.extensionFee)})</td>
                <td>{STATUS_LABELS[rental.status] || rental.status}</td>
                <td>
                  {rental.status === "RETURNED" ? (
                    <div className="settlement-info">
                      <div>Trả: {rental.returnedDate}</div>
                      <div>Trễ: {money(rental.lateFee)} · Hư hỏng: {money(rental.damageFee)}</div>
                      <div>Hoàn cọc: {money(rental.refundAmount)} · Thu thêm: {money(rental.extraCharge)}</div>
                    </div>
                  ) : "-"}
                </td>
                <td className="actions-cell">
                  {rental.status === "RESERVED" && (
                    <button type="button" onClick={() => handlePickUp(rental.id)}>
                      Nhận máy
                    </button>
                  )}
                  {rental.status === "PICKED_UP" && (
                    <button type="button" onClick={() => openReturnForm(rental)}>
                      Trả máy
                    </button>
                  )}
                  {(rental.status === "RESERVED" || rental.status === "PICKED_UP") && (
                    <button type="button" className="secondary" onClick={() => openExtendForm(rental)}>
                      Gia hạn
                    </button>
                  )}
                  <button type="button" className="secondary" onClick={() => handleShowHistory(rental.id)}>
                    Lịch sử
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {returnTarget && (
        <div className="card">
          <h3>Trả máy đơn #{returnTarget.id} ({returnTarget.device?.name})</h3>
          <p className="meta">
            Kỳ thuê: {returnTarget.startDate} → {returnTarget.endDate} · Tiền cọc: {money(returnTarget.deposit)} · Giá ngày: {money(returnTarget.device?.dailyRate)}
          </p>
          <form className="filter-row" onSubmit={handleReturnSubmit}>
            <label>
              Phí hư hỏng (VND){" "}
              <input
                type="text"
                value={damageFeeInput}
                onChange={(e) => setDamageFeeInput(e.target.value)}
                placeholder="0"
              />
            </label>
            <button type="submit">Xác nhận trả máy</button>
            <button type="button" className="secondary" onClick={() => setReturnTarget(null)}>Đóng</button>
          </form>
        </div>
      )}

      {extendTarget && (
        <div className="card">
          <h3>Gia hạn đơn #{extendTarget.id} ({extendTarget.device?.name})</h3>
          <p className="meta">Ngày kết thúc hiện tại: {extendTarget.endDate} · Đã gia hạn: {extendTarget.extensionCount}/2 lần</p>
          <form className="filter-row" onSubmit={handleExtendSubmit}>
            <label>
              Ngày trả mới <input type="date" value={newEndDate} onChange={(e) => setNewEndDate(e.target.value)} />
            </label>
            <button type="submit">Xác nhận gia hạn</button>
            <button type="button" className="secondary" onClick={() => setExtendTarget(null)}>Đóng</button>
          </form>
        </div>
      )}

      {historyData && (
        <div className="card">
          <div className="filter-row" style={{ justifyContent: "space-between", alignItems: "center" }}>
            <h3 style={{ margin: 0 }}>
              Lịch sử gia hạn đơn #{historyData.rental.id} ({historyData.rental.device?.name})
            </h3>
            <button type="button" className="secondary" onClick={() => setHistoryData(null)}>Đóng</button>
          </div>
          <p className="meta">
            Tổng số lần gia hạn: {historyData.rental.extensionCount} · Tổng phí gia hạn: {money(historyData.rental.extensionFee)}
          </p>
          {historyData.history.length === 0 ? (
            <p>Chưa có bản ghi gia hạn nào trong lịch sử.</p>
          ) : (
            <table>
              <thead>
                <tr>
                  <th>Lần</th><th>Ngày cũ</th><th>Ngày mới</th><th>Số ngày thêm</th><th>Phí gia hạn</th><th>Ngày thực hiện</th>
                </tr>
              </thead>
              <tbody>
                {historyData.history.map((item, idx) => (
                  <tr key={item.id}>
                    <td>#{idx + 1}</td>
                    <td>{item.oldEndDate}</td>
                    <td>{item.newEndDate}</td>
                    <td>{item.addedDays} ngày</td>
                    <td>{money(item.fee)}</td>
                    <td>{item.createdAt}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}

      <div className="card">
        <h3>Báo cáo trả máy</h3>
        <form className="filter-row" onSubmit={handleLoadReport}>
          <label>
            Từ ngày{" "}
            <input
              type="date"
              value={reportRange.from}
              onChange={(e) => setReportRange({ ...reportRange, from: e.target.value })}
            />
          </label>
          <label>
            Đến ngày{" "}
            <input
              type="date"
              value={reportRange.to}
              onChange={(e) => setReportRange({ ...reportRange, to: e.target.value })}
            />
          </label>
          <button type="submit">Xem báo cáo</button>
        </form>
        {reportData && (
          <table>
            <thead>
              <tr>
                <th>Khoảng ngày</th><th>Số đơn đã trả</th><th>Số đơn trả trễ</th><th>Tỷ lệ trả trễ</th><th>Doanh thu</th>
              </tr>
            </thead>
            <tbody>
              <tr>
                <td>{reportData.from} → {reportData.to}</td>
                <td>{reportData.returnedCount}</td>
                <td>{reportData.lateCount}</td>
                <td>{reportData.lateRate}%</td>
                <td>{money(reportData.revenue)}</td>
              </tr>
            </tbody>
          </table>
        )}
      </div>
    </div>
  );
}
