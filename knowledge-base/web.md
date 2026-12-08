# Web 前端面试题库与知识库

题库和示例回答由本项目编写。参考资料字段列出延伸阅读或标注课程自编内容。

| ID | 题型 | 难度 | 考点 | 面试题 | 评分锚点 | 优秀回答示例 | 来源 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| W01 | SCENARIO | 进阶 | 页面性能 | 一个 Vue 页面用户反馈“打开很慢”。你会怎么区分网络、脚本执行和渲染问题？ | 区分网络、主线程和渲染；结合 LCP、INP 与性能记录；验证优化前后 | 用 Network 检查首屏资源与瀑布图，用 Performance 查长任务和渲染。结合 LCP、INP 找影响用户的阶段，再做优化和对照。 | https://web.dev/articles/vitals |
| W02 | TECH | 基础 | Vue 响应式 | Vue 的 ref、reactive、computed 和 watch 分别适合什么场景？ | 区分基本状态、对象、派生状态和副作用；解释更新依赖 | 用 ref 保存可替换状态，用 reactive 管对象属性。computed 表达派生值，watch 处理依赖变化后的请求等副作用。 | https://vuejs.org/guide/essentials/reactivity-fundamentals.html |
| W03 | TECH | 基础 | 列表渲染 | 可编辑列表用数组下标当 key，插入一项后为什么可能出现错位？ | 解释虚拟 DOM 复用、组件局部状态和稳定身份 | 下标会随插入变化，旧节点可能绑定到不同数据。选用项目稳定唯一 ID 来保持组件和状态的对应关系。 | https://vuejs.org/guide/essentials/list.html#maintaining-state-with-key |
| W04 | TECH | 进阶 | 事件循环 | Promise.then、setTimeout 和同步代码的执行顺序怎么判断？ | 按任务与微任务解释；能描述微任务长队列的影响 | 同步栈执行结束后清空本轮微任务，再处理下一任务。持续排入微任务会挤压浏览器处理其他任务的机会。 | https://developer.mozilla.org/en-US/docs/Web/API/HTML_DOM_API/Microtask_guide |
| W05 | TECH | 基础 | 缓存与请求 | Cache-Control、ETag 和 304 分别在浏览器缓存中起什么作用？ | 区分新鲜度、条件请求与无响应体复用 | Cache-Control 决定何时可复用；失效后客户端可用 If-None-Match 发条件请求，304 让客户端复用缓存实体。 | https://developer.mozilla.org/en-US/docs/Web/HTTP/Guides/Caching |
| W06 | TECH | 基础 | 组件通信 | Vue 中父子组件和跨层组件共享状态分别怎么处理？ | 说明 props、emit、provide/inject、共享状态的职责 | 短距离使用明确的 props 和事件。跨组件共享数据用注入或状态管理，明确所有者，避免多处维护相同数据。 | https://vuejs.org/guide/components/props.html |
| W07 | TECH | 进阶 | 请求竞态 | 搜索框快速输入时旧请求晚返回，为什么会覆盖新结果？如何处理？ | 说明响应顺序与请求顺序不同；取消或版本匹配；处理空搜索与错误 | 防抖降低请求数，AbortController 取消旧请求，提交结果前再核对请求序号；清空搜索时发起状态版本更新。 | https://developer.mozilla.org/en-US/docs/Web/API/AbortController |
| W08 | TECH | 基础 | 可访问性 | 实现一个弹窗时，如何确保键盘和读屏用户能使用？ | 关注名称、焦点进入与回退、Tab、Esc 和背景交互 | 打开时把焦点移动到弹窗合适位置，限制 Tab 范围，Esc 关闭并归还焦点，同时提供可访问名称。 | https://www.w3.org/WAI/ARIA/apg/patterns/dialog-modal/ |
| W09 | TECH | 进阶 | 构建与加载 | 如何判断首屏 JS 包过大？路由拆包和动态 import 如何验证效果？ | 测量压缩后体积、加载和解析时间；说明按需边界与重复依赖 | 看构建产物和实际请求，按路由动态加载重页面。以弱网和低端设备观察首屏与切换开销，再确认共享依赖。 | https://vuejs.org/guide/best-practices/performance.html |
| W10 | TECH | 基础 | 布局与响应式 | 在窄屏下，Flex 和 Grid 怎么选择？如何验证布局不溢出？ | 理解一维与二维、最小宽和断点；覆盖字体缩放等输入 | 工具栏用一维 Flex，卡片矩阵用 Grid。验证小屏长文本、字体放大和明确的 min-width 约束。 | https://developer.mozilla.org/en-US/docs/Learn_web_development/Core/CSS_layout |
| W11 | PROJECT | 基础 | 项目贡献 | 挑一个 Vue 项目，介绍自己实现的一条用户路径和一个重要取舍。 | 解释使用者、个人实现、取舍和结果 | 从用户目标开始，讲路由、组件和接口划分，给出当时约束、决策和真实验证证据。 | 项目复盘题库 |
| W12 | PROJECT | 进阶 | 状态设计 | 说一个包含请求、加载和错误状态的页面。刷新和重试时怎么恢复？ | 说明页面状态与服务器状态、刷新来源、重试边界和一致性 | 由 URL 或服务器恢复业务状态，界面覆盖加载、空数据、失败和可重试。收到新响应前核对请求版本。 | 项目复盘题库 |
| W13 | PROJECT | 基础 | 组件设计 | 讲一个你封装的可复用组件。如何定义它的 API 和验证变更？ | 讲清 props、事件、插槽、受控数据与测试 | 先明确使用场景，给出稳定的输入输出；使用例和互动测试覆盖空态、禁用、校验和键盘操作。 | https://vuejs.org/guide/scaling-up/testing.html |
| W14 | PROJECT | 进阶 | 前端故障复盘 | 讲一次只有线上用户遇到的页面故障，你是怎么复现和修好的？ | 错误信息、环境差异、最小复现、上线验证 | 结合错误堆栈、浏览器版本与请求线索建立假设，用相同版本和数据构造最小复现，并监控修复后报错率。 | 项目复盘题库 |
| W15 | SCENARIO | 进阶 | 大列表 | 页面要浏览一万条记录并支持搜索。怎么让滚动和筛选都流畅？ | 结合按需加载、虚拟列表、服务端筛选、稳定键与测量 | 服务端分页并按关键词查，虚拟列表控制 DOM 数量。使用稳定键和请求取消，测滚动帧率及筛选完成时间。 | https://vuejs.org/guide/best-practices/performance.html |
| W16 | SCENARIO | 进阶 | 表单可靠性 | 表单提交后用户连续点两次，网络又在等待期间断了，界面怎么处理？ | 处理中状态、幂等标识、错误可恢复和结果确认 | 点击后禁用重复提交，同时发送请求 ID。超时后保留表单，查询已有结果或以相同 ID 重试并提示状态。 | 项目复盘题库 |
| W17 | SCENARIO | 基础 | 语音交互 | 浏览器麦克风权限被拒绝或录音上传失败，该怎样维护面试过程？ | 解释权限、失败提示、文字切换、内容与轮次保留 | 按用户动作申请权限，失败说明原因并允许文字回答；保留文本和已录音，允许重试且不推进后端轮次。 | https://developer.mozilla.org/en-US/docs/Web/API/MediaDevices/getUserMedia |
| W18 | BEHAVIOR | 基础 | 技术沟通 | 设计稿细节和上线时间冲突，你怎样和设计及产品确定优先级？ | 用用户影响说明取舍并定义临时与后续方案 | 把操作阻塞、可访问性等影响用户的细节优先解决；形成共同的验收条目和后续迭代日期。 | 沟通训练题库 |
| W19 | BEHAVIOR | 基础 | 协作复盘 | 讲一次与后端字段约定不一致的问题，你如何修复并防止复发？ | 明确接口契约、兼容策略、自动化联调和结果 | 确认双方对空值和枚举的预期，兼容旧字段并注明切换期。补充契约与错误场景测试减少重复问题。 | 沟通训练题库 |
| W20 | BEHAVIOR | 基础 | 需求澄清 | 用户说“表单很难用”，你会如何把反馈转成可验证的设计与实现任务？ | 用任务流定位问题、定义指标、验证迭代效果 | 确认在哪一步卡住、设备和输入数据，观察完成率与耗时。针对主要障碍迭代，再用同场景验证。 | 沟通训练题库 |
