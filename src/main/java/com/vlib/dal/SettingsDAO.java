package com.vlib.dal;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import com.vlib.model.Settings;

/** Đọc / lưu cài đặt quy định mượn trả (bảng settings, 1 dòng). */
public class SettingsDAO extends DBContext {

    public Settings get() {
        Settings s = new Settings();
        try (PreparedStatement st = connection.prepareStatement("SELECT * FROM settings WHERE id = 1");
             ResultSet rs = st.executeQuery()) {
            if (rs.next()) {
                s.setLoanDays(rs.getInt("loan_days"));
                s.setMaxBooks(rs.getInt("max_books"));
                s.setFinePerDay(rs.getLong("fine_per_day"));
                s.setRenewTimes(rs.getInt("renew_times"));
                s.setReserveHoldDays(rs.getInt("reserve_hold_days"));
                s.setRemindBeforeDays(rs.getInt("remind_before_days"));
                s.setLibraryName(rs.getString("library_name"));
                s.setEmail(rs.getString("email"));
                s.setBankBin(rs.getString("bank_bin"));
                s.setBankAccount(rs.getString("bank_account"));
                s.setBankHolder(rs.getString("bank_holder"));
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return s;
    }

    public void update(Settings s) {
        String sql = "UPDATE settings SET loan_days=?, max_books=?, fine_per_day=?, renew_times=?, "
                   + "reserve_hold_days=?, remind_before_days=?, library_name=?, email=?, "
                   + "bank_bin=?, bank_account=?, bank_holder=? WHERE id = 1";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setInt(1, s.getLoanDays());
            st.setInt(2, s.getMaxBooks());
            st.setLong(3, s.getFinePerDay());
            st.setInt(4, s.getRenewTimes());
            st.setInt(5, s.getReserveHoldDays());
            st.setInt(6, s.getRemindBeforeDays());
            st.setString(7, s.getLibraryName());
            st.setString(8, s.getEmail());
            st.setString(9, s.getBankBin());
            st.setString(10, s.getBankAccount());
            st.setString(11, s.getBankHolder());
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }
}
