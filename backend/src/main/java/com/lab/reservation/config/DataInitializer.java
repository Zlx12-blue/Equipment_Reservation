package com.lab.reservation.config;

import com.lab.reservation.entity.Device;
import com.lab.reservation.entity.User;
import com.lab.reservation.repository.DeviceRepository;
import com.lab.reservation.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** 首次启动初始化测试账号与示例设备,便于验收演示 */
@Component
@RequiredArgsConstructor
public class DataInitializer implements ApplicationRunner {

    private final UserRepository userRepository;
    private final DeviceRepository deviceRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(ApplicationArguments args) {
        if (userRepository.count() == 0) {
            createUser("student1", "张同学", User.Role.STUDENT);
            createUser("teacher1", "李老师", User.Role.TEACHER);
            createUser("admin", "管理员", User.Role.ADMIN);
        }
        ensureDevice("示波器", "DS1054Z", "实验楼 A-301",
                "4 通道数字示波器,带宽 100MHz,采样率 1GSa/s");
        ensureDevice("3D 打印机", "Ender-3 V3", "实验楼 B-102",
                "桌面级 FDM 3D 打印机,成型尺寸 220×220×250mm");
        ensureDevice("高性能工作站", "ThinkStation P620", "实验楼 A-405",
                "64 核线程撕裂者 / 128GB 内存 / RTX A5000,用于仿真与渲染");
        ensureDevice("频谱分析仪", "N9320B", "实验楼 A-301",
                "频率范围 9kHz~3GHz,支持 EMI 预兼容测试");
        ensureDevice("数字万用表", "Fluke 8846A", "实验楼 A-301",
                "6 位半高精度台式万用表,支持温度与电容测量");
        ensureDevice("激光切割机", "CO2-60W", "实验楼 B-102",
                "60W CO2 激光雕刻切割机,工作幅面 600×400mm");
        ensureDevice("GPU 服务器", "PowerEdge R750", "机房 C-101",
                "双路 Xeon / 4×RTX 4090,用于深度学习模型训练");
        ensureDevice("无人机开发平台", "Matrice 350 RTK", "实验楼 B-203",
                "行业级无人机,支持负载扩展与 SDK 二次开发");
        ensureDevice("电子分析天平", "XSR205", "实验楼 A-102",
                "十万分之一克高精度分析天平,量程 81g/220g");
        ensureDevice("生物显微镜", "BX53", "实验楼 A-201",
                "研究级正置生物显微镜,支持明场/相差/荧光观察");
    }

    private void createUser(String username, String realName, User.Role role) {
        User u = new User();
        u.setUsername(username);
        u.setPassword(passwordEncoder.encode("123456"));
        u.setRealName(realName);
        u.setRole(role);
        userRepository.save(u);
    }

    /** 按名称幂等插入:已存在则跳过,保证重启不会重复生成 */
    private void ensureDevice(String name, String model, String location, String description) {
        if (deviceRepository.findByName(name).isPresent()) {
            return;
        }
        Device d = new Device();
        d.setName(name);
        d.setModel(model);
        d.setLocation(location);
        d.setDescription(description);
        d.setStatus(Device.Status.AVAILABLE);
        deviceRepository.save(d);
    }
}
