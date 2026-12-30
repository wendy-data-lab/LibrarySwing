package library;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.math.BigDecimal;
import java.sql.*;

public class StatPanel extends JPanel implements Reloadable {
    private DefaultTableModel mType, mRatio, mReader, mStock;
    private JButton btnRefresh;

    public StatPanel() {
        setLayout(new BorderLayout());
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        btnRefresh = new JButton("刷新统计");
        top.add(btnRefresh);

        JPanel grid = new JPanel(new GridLayout(2, 2, 10, 10));
        UiUtil.pad(grid, 8, 8, 8, 8);
        mType = addBox(grid, "图书类型比例（各分类馆藏副本数占总馆藏的比例）",
                new String[]{"图书分类", "馆藏副本数", "已借出", "馆藏占比(%)"});
        mRatio = addBox(grid, "借阅比例统计（借阅比例 = 累计借阅次数 ÷ 馆藏副本数 × 100%）",
                new String[]{"图书分类", "馆藏副本数", "累计借阅次数", "当前在借", "借阅比例(%)"});
        mReader = addBox(grid, "读者借阅数量统计（按累计借阅次数排序）",
                new String[]{"账号", "姓名", "读者类型", "累计借阅", "当前在借", "最大可借", "累计罚款(元)"});
        mStock = addBox(grid, "库存与借出比例（按图书分类汇总，及时反映库存状态）",
                new String[]{"图书分类", "馆藏副本", "可借阅", "已借出", "可借比例(%)", "借出比例(%)"});
        add(grid, BorderLayout.CENTER);

        btnRefresh.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { refreshData(); }
        }); // 刷新按钮绑定事件，手动触发统计数据重查

        refreshData();
    }

    public void reload() {
        refreshData();
    } // 实现Reloadable接口，切换标签页自动调用刷新，统一页面刷新规范

    private DefaultTableModel addBox(JPanel parent, String title, String[] cols) {
        JPanel box = new JPanel(new BorderLayout(0, 4));
        box.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(180, 180, 180)),
                BorderFactory.createEmptyBorder(6, 6, 6, 6)));
        JLabel lbl = new JLabel(title);
        lbl.setFont(lbl.getFont().deriveFont(Font.BOLD, 12f));
        box.add(lbl, BorderLayout.NORTH);
        DefaultTableModel m = UiUtil.readOnlyModel(cols); // 获取只读表格模型，禁止直接在表格修改数据
        JTable t = new JTable(m);
        t.setRowHeight(22);
        box.add(new JScrollPane(t), BorderLayout.CENTER);
        parent.add(box);
        return m;
    }

    private String pct(ResultSet rs, String col) throws SQLException {
        BigDecimal v = rs.getBigDecimal(col);
        return v == null ? "0.00" : v.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString(); // 保留两位小数，四舍五入格式化百分比
    }

    private void refreshData() {
        Connection conn = DBUtil.getConn();
        if (conn == null) { UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！"); return; }
        Statement st = null; // Statement用于静态查询，适合固定统计SQL
        ResultSet rs = null; // 结果集，存放统计查询返回的数据
        try {
            st = conn.createStatement();

            mType.setRowCount(0); // 清空旧表格数据，防止多次查询数据叠加
            rs = st.executeQuery(
                    "select bt.cname, count(b.bid) as cnt, "
                    + "sum(case when b.status='已借出' then 1 else 0 end) as lent, "
                    + "cast(count(b.bid)*100.0/nullif((select count(*) from book),0) as decimal(8,2)) as pct "
                    + "from btype bt left join book b on bt.cid=b.cid "
                    + "group by bt.cid, bt.cname order by bt.cid"); // 按分类统计副本数、已借出数与占比，left join保证无图书的分类也显示
            while (rs.next()) { // 游标循环遍历每一行统计结果
                mType.addRow(new Object[]{rs.getString("cname"), rs.getInt("cnt"), rs.getInt("lent"), pct(rs, "pct")});
            }
            rs.close();

            mRatio.setRowCount(0);
            rs = st.executeQuery(
                    "select bt.cname, count(distinct b.bid) as copies, count(bw.bid) as times, "
                    + "count(distinct case when bw.bid is not null and bw.returntime is null then b.bid end) as cur, "
                    + "cast(count(bw.bid)*100.0/nullif(count(distinct b.bid),0) as decimal(8,2)) as pct "
                    + "from btype bt left join book b on bt.cid=b.cid left join borrow bw on bw.bid=b.bid "
                    + "group by bt.cid, bt.cname order by bt.cid"); // 多表左连接，统计借阅记录，区分历史借阅和当前未归还记录
            while (rs.next()) {
                mRatio.addRow(new Object[]{rs.getString("cname"), rs.getInt("copies"), rs.getInt("times"),
                        rs.getInt("cur"), pct(rs, "pct")});
            }
            rs.close();

            mReader.setRowCount(0);
            rs = st.executeQuery(
                    "select r.acc, r.name, isnull(rt.tname,'未分配') as tname, count(bw.bid) as total, "
                    + "sum(case when bw.bid is not null and bw.returntime is null then 1 else 0 end) as cur, "
                    + "isnull(rt.maxnum,0) as maxnum, isnull(sum(bw.fine),0) as fine "
                    + "from reader r left join rtype rt on r.tid=rt.tid left join borrow bw on bw.acc=r.acc "
                    + "group by r.acc, r.name, rt.tname, rt.maxnum order by total desc, r.acc"); // 读者关联读者类型表、借阅表，isnull处理空值，按借阅量降序
            while (rs.next()) {
                mReader.addRow(new Object[]{rs.getString("acc"), rs.getString("name"), rs.getString("tname"),
                        rs.getInt("total"), rs.getInt("cur"), rs.getInt("maxnum"), UiUtil.fmtMoney(rs.getBigDecimal("fine"))});
            }
            rs.close();

            mStock.setRowCount(0);
            rs = st.executeQuery(
                    "select bt.cname, count(b.bid) as total, "
                    + "sum(case when b.status='可借阅' then 1 else 0 end) as avail, "
                    + "sum(case when b.status='已借出' then 1 else 0 end) as lent, "
                    + "cast(sum(case when b.status='可借阅' then 1 else 0 end)*100.0/nullif(count(b.bid),0) as decimal(8,2)) as availpct, "
                    + "cast(sum(case when b.status='已借出' then 1 else 0 end)*100.0/nullif(count(b.bid),0) as decimal(8,2)) as lentpct "
                    + "from btype bt left join book b on bt.cid=b.cid "
                    + "group by bt.cid, bt.cname order by bt.cid"); // 根据图书状态区分可借阅、已借出，计算分类内占比
            while (rs.next()) {
                mStock.addRow(new Object[]{rs.getString("cname"), rs.getInt("total"), rs.getInt("avail"),
                        rs.getInt("lent"), pct(rs, "availpct"), pct(rs, "lentpct")});
            }
            rs.close();
        } catch (SQLException e) { // 捕获SQL异常，统计查询出错时弹窗提示
            UiUtil.error(this, "统计查询失败：" + DBUtil.friendlyMessage(e));
        } finally {
            DBUtil.close(rs, st, conn); // 统一释放结果集、语句、连接资源，防止数据库连接泄漏
        }
    }
}
