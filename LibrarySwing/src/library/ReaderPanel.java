package library;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class ReaderPanel extends JPanel implements Reloadable {
    private JTextField txtKey;
    private JComboBox<String> cbStatus, cbType; 
    private JTable table; 
    private DefaultTableModel model; 
    private JButton btnQuery, btnReset, btnAdd, btnEdit, btnDel; 
    private List<Integer> typeIds = new ArrayList<Integer>(); // 映射集合，保存下拉框对应的tid，界面文字和数据库主键一一对应，方便拿到外键值

    public ReaderPanel() {
        setLayout(new BorderLayout());
        JPanel top = new JPanel(new GridLayout(2, 1));
        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        row1.add(new JLabel("账号/姓名："));
        txtKey = new JTextField(12);
        row1.add(txtKey);
        row1.add(new JLabel("状态："));
        cbStatus = new JComboBox<String>(new String[]{"全部状态", "正常", "禁用(禁止借书)"}); // 状态枚举选项，和数据库status字段取值保持一致
        row1.add(cbStatus);
        row1.add(new JLabel("读者类型："));
        cbType = new JComboBox<String>();
        row1.add(cbType);
        btnQuery = new JButton("查询");
        btnReset = new JButton("重置");
        row1.add(btnQuery);
        row1.add(btnReset);
        top.add(row1);

        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        btnAdd = new JButton("新增读者");
        btnEdit = new JButton("修改读者");
        btnDel = new JButton("删除读者");
        row2.add(btnAdd);
        row2.add(btnEdit);
        row2.add(btnDel);
        JLabel tip = new JLabel("提示：账号状态请在【系统安全与维护】中修改。"); // 数据库完整性约束知识点，对应教材关系数据库完整性
        tip.setForeground(Color.GRAY);
        row2.add(tip);
        top.add(row2);
        add(top, BorderLayout.NORTH);

        model = UiUtil.readOnlyModel("账号", "姓名", "性别", "电话", "状态", "类型编号", "读者类型", "最大可借(本)", "借期(天)"); // 只读模型，禁止直接在表格修改，所有修改走弹窗，保证数据校验统一
        table = UiUtil.readOnlyTable(model);
        add(new JScrollPane(table), BorderLayout.CENTER);

        btnQuery.addActionListener(new ActionListener() { // 按钮事件绑定，Swing事件监听机制，点击触发回调
            public void actionPerformed(ActionEvent e) { loadData(); }
        });
        cbStatus.addActionListener(new ActionListener() { // 下拉选择监听器，切换选项自动刷新，实现实时筛选
            public void actionPerformed(ActionEvent e) { if (isDisplayable()) loadData(); }
        });
        cbType.addActionListener(new ActionListener() { // 下拉选择监听器，切换读者类型自动重新查询
            public void actionPerformed(ActionEvent e) { if (isDisplayable()) loadData(); }
        });
        btnReset.addActionListener(new ActionListener() { // 重置逻辑，清空所有筛选条件，回到全量查询状态
            public void actionPerformed(ActionEvent e) {
                txtKey.setText("");
                cbStatus.setSelectedIndex(0);
                if (cbType.getItemCount() > 0) cbType.setSelectedIndex(0);
                loadData();
            }
        });
        btnAdd.addActionListener(new ActionListener() { // 新增按钮，传入null，标记新增模式
            public void actionPerformed(ActionEvent e) { showDialog(null, false); }
        });
        btnEdit.addActionListener(new ActionListener() { // 修改按钮，先判断是否选中行，再取出主键账号传入弹窗
            public void actionPerformed(ActionEvent e) {
                int r = table.getSelectedRow();
                if (r < 0) { UiUtil.info(ReaderPanel.this, "请先选中要修改的读者"); return; }
                showDialog(String.valueOf(model.getValueAt(r, 0)), true);
            }
        });
        btnDel.addActionListener(new ActionListener() { // 删除按钮，调用独立删除方法，分离业务代码
            public void actionPerformed(ActionEvent e) { doDelete(); }
        });

        reload(); // 页面初始化统一刷新入口，保证页面加载立刻展示数据
    }

    public void reload() {
        loadTypes(); // 优先加载外键类型表，下拉选项先准备好，避免先加载读者数据但下拉为空
        loadData(); // 加载读者主表数据
    }

    private void loadTypes() {
        Integer prevTid = null; // 保存上一次选中的主键，加载完成后尽量保持选中不变，提升交互体验
        int prevIdx = cbType.getSelectedIndex();
        if (prevIdx > 0 && prevIdx - 1 < typeIds.size()) prevTid = typeIds.get(prevIdx - 1);

        typeIds.clear(); // 清空旧集合，防止多次加载造成数据叠加
        cbType.removeAllItems();
        cbType.addItem("全部类型");
        Connection conn = DBUtil.getConn(); // 通过工具类获取连接，统一管理连接，解耦连接代码
        if (conn == null) return;
        PreparedStatement pst = null; // 使用预编译语句，核心作用防止SQL注入，数据库安全知识点
        ResultSet rs = null; // 结果集，封装数据库返回的多行记录，是JDBC读取查询结果的标准对象
        try {
            pst = conn.prepareStatement("select tid,tname,maxnum,days from rtype order by tid"); // 查询读者类型表，按主键升序，结果有序
            rs = pst.executeQuery(); // executeQuery专门用于select查询，返回结果集
            int selectIdx = 0;
            while (rs.next()) { // rs.next()移动游标，判断是否还有下一行记录，遍历结果集标准写法
                int tid = rs.getInt("tid");
                typeIds.add(tid);
                cbType.addItem(tid + " - " + rs.getString("tname") + "（限" + rs.getInt("maxnum") + "本/" + rs.getInt("days") + "天）");
                if (prevTid != null && prevTid == tid) selectIdx = typeIds.size();
            }
            cbType.setSelectedIndex(selectIdx);
        } catch (SQLException e) {
            UiUtil.error(this, "加载读者类型失败：" + DBUtil.friendlyMessage(e)); // 捕获JDBC异常，友好提示，不直接抛出原始堆栈给用户
        } finally {
            DBUtil.close(rs, pst, conn); // finally块关闭资源，无论正常执行还是异常，都释放连接，避免数据库连接泄漏
        }
    }

    private void loadData() {
        StringBuilder sql = new StringBuilder(
                "select r.acc, r.name, r.sex, r.phone, coalesce(nullif(r.status,''),'正常') as status, "
                + "r.tid, rt.tname, rt.maxnum, rt.days from reader r left join rtype rt on r.tid = rt.tid where 1=1"); // left左外连接，读者没有分配类型也能查出；where 1=1方便后续动态拼接多个筛选条件
        List<Object> params = new ArrayList<Object>(); // 参数容器，存放预编译参数，动态拼接条件时统一传参
        String kw = txtKey.getText().trim(); // trim去除前后空格，避免用户输入多余空格造成匹配失败
        if (!kw.equals("")) { // 判断关键词非空，追加模糊查询条件
            sql.append(" and (r.acc like ? or r.name like ?)"); // or实现账号、姓名二选一匹配
            params.add("%" + kw + "%"); // %是通配符，代表任意字符，实现模糊查询
            params.add("%" + kw + "%");
        }
        if (cbStatus.getSelectedIndex() == 1) {
            sql.append(" and coalesce(nullif(r.status,''),'正常') = ?"); // coalesce函数处理空值，统一状态字段的判断逻辑
            params.add("正常");
        } else if (cbStatus.getSelectedIndex() == 2) {
            sql.append(" and coalesce(nullif(r.status,''),'正常') = ?");
            params.add("禁用");
        }
        if (cbType.getSelectedIndex() > 0 && cbType.getSelectedIndex() - 1 < typeIds.size()) {
            sql.append(" and r.tid = ?"); // 按外键tid筛选，外键关联类型表
            params.add(typeIds.get(cbType.getSelectedIndex() - 1));
        }
        sql.append(" order by r.acc"); // 排序子句，保证查询结果稳定有序

        Connection conn = DBUtil.getConn();
        if (conn == null) { UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！"); return; }
        PreparedStatement pst = null;
        ResultSet rs = null;
        try {
            model.setRowCount(0); // 清空模型原有行，防止新查询结果和旧数据叠加
            pst = conn.prepareStatement(sql.toString());
            for (int i = 0; i < params.size(); i++) pst.setObject(i + 1, params.get(i)); // 循环绑定参数，预编译参数下标从1开始，和Java数组从0开始区分
            rs = pst.executeQuery();
            while (rs.next()) {
                model.addRow(new Object[]{
                        rs.getString("acc"), // 读者账号，主键，唯一标识一条读者记录
                        rs.getString("name"),
                        rs.getString("sex") == null ? "" : rs.getString("sex"), // null值转换为空字符串，优化界面展示效果
                        rs.getString("phone") == null ? "" : rs.getString("phone"),
                        rs.getString("status"),
                        rs.getObject("tid") == null ? "" : rs.getInt("tid"), // getObject兼容null，直接getInt遇到null会报错
                        rs.getString("tname") == null ? "未分配" : rs.getString("tname"),
                        rs.getObject("maxnum") == null ? "—" : rs.getInt("maxnum"),
                        rs.getObject("days") == null ? "—" : rs.getInt("days")
                });
            }
        } catch (SQLException e) {
            UiUtil.error(this, "查询失败：" + DBUtil.friendlyMessage(e));
        } finally {
            DBUtil.close(rs, pst, conn);
        }
    }

    private void showDialog(String oldAcc, boolean edit) {
        String initName = "", initSex = "男", initPhone = "", initPwd = "";
        Integer initTid = null;

        if (edit) { // 修改模式，先根据主键查询原有记录，回填表单
            Connection conn = DBUtil.getConn();
            if (conn == null) { UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！"); return; }
            PreparedStatement pst = null;
            ResultSet rs = null;
            try {
                pst = conn.prepareStatement("select name,sex,phone,pwd,tid from reader where acc = ?"); // 主键查询，查询效率高
                pst.setString(1, oldAcc);
                rs = pst.executeQuery();
                if (rs.next()) {
                    initName = rs.getString("name");
                    initSex = rs.getString("sex") == null ? "男" : rs.getString("sex");
                    initPhone = rs.getString("phone") == null ? "" : rs.getString("phone");
                    initPwd = rs.getString("pwd") == null ? "" : rs.getString("pwd");
                    initTid = rs.getObject("tid") == null ? null : rs.getInt("tid");
                }
            } catch (SQLException e) {
                UiUtil.error(this, "读取读者信息失败：" + DBUtil.friendlyMessage(e));
                return;
            } finally {
                DBUtil.close(rs, pst, conn);
            }
        }

        JTextField txtAcc = new JTextField(oldAcc == null ? "" : oldAcc);
        JTextField txtName = new JTextField(initName);
        JComboBox<String> cbSex = new JComboBox<>(new String[]{"男", "女"});
        cbSex.setSelectedItem(initSex);
        JTextField txtPhone = new JTextField(initPhone);
        JTextField txtPwd = new JTextField(initPwd);
        JComboBox<String> cbSelType = new JComboBox<>();
        List<Integer> selTidList = new ArrayList<>();

        Connection conn = DBUtil.getConn();
        if (conn != null) {
            PreparedStatement pst = null;
            ResultSet rs = null;
            try {
                cbSelType.addItem("未分配"); // 未分配对应数据库tid为null
                pst = conn.prepareStatement("select tid,tname from rtype order by tid");
                rs = pst.executeQuery();
                while (rs.next()) {
                    int tid = rs.getInt("tid");
                    selTidList.add(tid);
                    cbSelType.addItem(tid + " - " + rs.getString("tname"));
                }
                if (initTid == null) cbSelType.setSelectedIndex(0);
                else {
                    for (int i = 0; i < selTidList.size(); i++) {
                        if (selTidList.get(i).equals(initTid)) cbSelType.setSelectedIndex(i + 1);
                    }
                }
            } catch (SQLException e) {
                UiUtil.error(this, "弹窗加载类型失败");
            } finally {
                DBUtil.close(rs, pst, conn);
            }
        }

        JPanel form = new JPanel(new GridLayout(7, 2, 5, 5));
        form.add(new JLabel("账号：")); form.add(txtAcc);
        form.add(new JLabel("姓名：")); form.add(txtName);
        form.add(new JLabel("性别：")); form.add(cbSex);
        form.add(new JLabel("电话：")); form.add(txtPhone);
        form.add(new JLabel("密码：")); form.add(txtPwd);
        form.add(new JLabel("读者类型：")); form.add(cbSelType);

        int ok = JOptionPane.showConfirmDialog(this, form, edit ? "修改读者" : "新增读者", JOptionPane.OK_CANCEL_OPTION);
        if (ok != JOptionPane.OK_OPTION) return; // 用户点击取消，直接放弃保存

        String acc = txtAcc.getText().trim();
        String name = txtName.getText().trim();
        String sex = (String) cbSex.getSelectedItem();
        String phone = txtPhone.getText().trim();
        String pwd = txtPwd.getText().trim();
        Integer saveTid = cbSelType.getSelectedIndex() == 0 ? null : selTidList.get(cbSelType.getSelectedIndex() - 1);

        if (acc.isEmpty() || name.isEmpty() || pwd.isEmpty()) { // 业务层非空校验，补充数据库约束，提前拦截非法输入
            UiUtil.info(this, "账号、姓名、密码不允许为空！");
            return;
        }

        Connection connSave = DBUtil.getConn();
        if (connSave == null) return;
        PreparedStatement pstSave = null;
        try {
            if (edit) { // 修改分支，update语句，按主键更新指定记录
                pstSave = connSave.prepareStatement("update reader set name=?,sex=?,phone=?,pwd=?,tid=? where acc=?");
                pstSave.setString(1, name);
                pstSave.setString(2, sex);
                pstSave.setString(3, phone.isEmpty() ? null : phone);
                pstSave.setString(4, pwd);
                if (saveTid == null) pstSave.setNull(5, Types.INTEGER); // setNull用来给字段赋值null，指定字段数据类型
                else pstSave.setInt(5, saveTid);
                pstSave.setString(6, oldAcc);
            } else { // 新增分支，insert语句，插入一条全新读者记录
                pstSave = connSave.prepareStatement("insert into reader(acc,name,sex,phone,pwd,tid,status) values (?,?,?,?,?,?,?)");
                pstSave.setString(1, acc);
                pstSave.setString(2, name);
                pstSave.setString(3, sex);
                pstSave.setString(4, phone.isEmpty() ? null : phone);
                pstSave.setString(5, pwd);
                if (saveTid == null) pstSave.setNull(6, Types.INTEGER);
                else pstSave.setInt(6, saveTid);
                pstSave.setString(7, "正常"); // 新增读者默认状态正常
            }
            pstSave.executeUpdate(); // executeUpdate用于insert、update、delete，返回受影响行数
            UiUtil.info(this, edit ? "修改成功！" : "新增成功！");
            reload(); // 保存完成刷新表格，同步数据库最新状态
        } catch (SQLException e) {
            UiUtil.error(this, "保存失败：" + DBUtil.friendlyMessage(e)); // 这里可以捕获主键重复、外键不存在等数据库完整性异常
        } finally {
            DBUtil.close(null, pstSave, connSave);
        }
    }

    private void doDelete() {
        int row = table.getSelectedRow();
        if (row < 0) { UiUtil.info(this, "请先选中一条读者记录！"); return; }
        String acc = String.valueOf(model.getValueAt(row, 0));
        int choose = JOptionPane.showConfirmDialog(this, "确定删除账号【" + acc + "】吗？删除后无法恢复！", "删除确认", JOptionPane.YES_NO_OPTION); // 二次确认，防止误操作删除数据
        if (choose != JOptionPane.YES_OPTION) return;

        Connection conn = DBUtil.getConn();
        if (conn == null) return;
        PreparedStatement pst = null;
        try {
            pst = conn.prepareStatement("delete from reader where acc = ?"); // 根据主键删除，定位精准
            pst.setString(1, acc);
            pst.executeUpdate();
            UiUtil.info(this, "删除成功！");
            reload();
        } catch (SQLException e) {
            UiUtil.error(this, "删除失败：" + DBUtil.friendlyMessage(e)); // 如果该读者存在借阅记录，外键引用约束会阻止删除，抛出异常
        } finally {
            DBUtil.close(null, pst, conn);
        }
    }
}
