# android-bridge

自写安卓桥 App（com.youfly.androidbridge），替代 ADB 轮询链路的测试版：

- **通知监听**：微信通知事件触发，POST 到 ai-agent 接收端（默认
  `http://192.168.2.2:8788/notify`），不再 1 分钟轮询
- **剪贴板写入**：`am start -n com.youfly.androidbridge/.ClipActivity --es text_b64 <base64>`
- **无障碍元素树**：广播 `com.youfly.androidbridge.DUMP_TREE` 后把当前窗口
  可见文字与坐标 POST 回 ai-agent（只读，不点击）
- 配置端点：广播 `com.youfly.androidbridge.CONFIG --es url <url>`

构建：GitHub Actions（无 Gradle），产物在 Release `latest`。
权限：通知使用权 + 无障碍服务，需手动或 ADB 授予。
