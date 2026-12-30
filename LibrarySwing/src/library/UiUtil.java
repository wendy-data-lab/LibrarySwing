package library;

import java.awt.Component;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.text.SimpleDateFormat;

import javax.swing.BorderFactory;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

public class UiUtil {
    public static void info(Component parent, String msg) {
        JOptionPane.showMessageDialog(parent, msg, "提示", JOptionPane.INFORMATION_MESSAGE);
    } // 弹出普通信息提示框

    public static void error(Component parent, String msg) {
        JOptionPane.showMessageDialog(parent, msg, "提示", JOptionPane.WARNING_MESSAGE);
    } // 弹出警告提示框，用于报错提醒

    public static boolean confirm(Component parent, String msg) {
        return JOptionPane.showConfirmDialog(parent, msg, "确认", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
    } // 确认对话框，返回布尔值判断用户是否选择“是”

    public static DefaultTableModel readOnlyModel(String... cols) {
        return new DefaultTableModel(cols, 0) {
            public boolean isCellEditable(int row, int col) {
                return false;
            } // 重写方法，关闭单元格编辑权限，防止直接在表格修改数据
        };
    } // 封装只读表格模型，统一项目表格规范

    public static JTable readOnlyTable(DefaultTableModel model) {
        JTable t = new JTable(model);
        t.setRowHeight(24);
        t.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        return t;
    } // 构建只读表格，设置单行选中，避免多选操作混乱

    public static String fmtTs(Timestamp ts) {
        return ts == null ? "未归还" : new SimpleDateFormat("yyyy-MM-dd HH:mm").format(ts);
    } // 时间戳格式化，null对应未归还，适配借阅归还时间展示

    public static String fmtMoney(BigDecimal v) {
        return v == null ? "0.00" : v.setScale(2, RoundingMode.HALF_UP).toPlainString();
    } // 金额格式化，保留两位小数，四舍五入，空值显示0.00

    public static void pad(JPanel p, int top, int left, int bottom, int right) {
        p.setBorder(BorderFactory.createEmptyBorder(top, left, bottom, right));
    } // 给面板设置内边距，统一页面间距样式
}
