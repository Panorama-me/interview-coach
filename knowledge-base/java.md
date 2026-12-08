# Java 后端面试题库与知识库

题库和示例回答由本项目编写。参考资料字段列出延伸阅读或标注课程自编内容。

| ID | 题型 | 难度 | 考点 | 面试题 | 评分锚点 | 优秀回答示例 | 来源 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| J01 | SCENARIO | 进阶 | 性能定位 | 一个 Spring Boot 接口的 P95 从 200ms 升到了 2s。你会如何定位和验证原因？ | 区分网关、应用、SQL 和下游；用链路、线程池和连接池指标缩小范围；给出对照与回归 | 先按接口和时间窗口查看错误率与 P95，使用 trace 拆解应用、数据库及下游耗时。若 DB 段变长就结合连接池等待与执行计划，修复后压测并比较 P95 和错误率。 | https://docs.spring.io/spring-boot/reference/actuator/metrics.html |
| J02 | TECH | 基础 | Java 集合 | HashMap 如何处理冲突？并发场景下你会怎么选择集合？ | 解释哈希桶、冲突与扩容；区分线程安全与复合操作原子性 | 查找先按哈希定位桶再比较键；冲突集中会拉长搜索。共享写时选 ConcurrentHashMap，读改写用 compute 或外部同步。 | https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/HashMap.html |
| J03 | TECH | 进阶 | 线程池 | 你的请求线程池出现排队。如何选择线程数、队列与拒绝策略？ | 区分 CPU 和阻塞负载；有界队列和背压；关注等待时长及活跃线程 | 根据阻塞占比与下游容量压测，限制队列长度并明确拒绝反馈。监控队列等待、拒绝数、吞吐与尾延迟。 | https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ThreadPoolExecutor.html |
| J04 | TECH | 基础 | 事务传播 | 同类中的一个普通方法调用另一个带 @Transactional 的方法，为什么可能没有新事务？ | 说明代理与自调用、传播行为、默认回滚规则 | 代理模式下自调用绕过代理。将事务边界提取到另一个 Bean，对外通过代理调用，并按异常类型配置回滚及传播。 | https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html |
| J05 | TECH | 基础 | 数据库索引 | 有联合索引 (user_id, created_at)，怎样分析不同筛选和排序条件能否获益？ | 描述前导列、范围条件和排序；检查 EXPLAIN、选择率与成本 | 先看条件能约束哪些前导列和排序方向，随后比较实际执行计划与扫描行数。只筛时间也要看数据库版本及数据分布。 | https://www.postgresql.org/docs/current/indexes-multicolumn.html |
| J06 | TECH | 进阶 | 事务隔离 | 两个用户同时修改库存时，数据库隔离级别和扣减语句各能解决什么？ | 描述丢失更新风险、原子条件更新、事务与冲突处理 | 使用带 stock > 0 条件的原子 UPDATE 并检查影响行数；更复杂约束用合适锁或可序列化事务，并捕获冲突后重试。 | https://www.postgresql.org/docs/current/transaction-iso.html |
| J07 | TECH | 基础 | HTTP 接口 | PUT、POST 和 PATCH 在资源更新里的语义不同在哪里？ | 创建与替换或局部更新；区分幂等语义及实际副作用 | 用 PUT 表示对已知资源的替换，PATCH 表示部分修改，POST 多用于提交处理或服务端分配 ID。实际副作用需在实现中控制。 | https://developer.mozilla.org/zh-CN/docs/Web/HTTP/Reference/Methods |
| J08 | TECH | 进阶 | JVM 内存 | 怎样区分 Java OOM、堆内对象积压和频繁 GC？ | 先检查错误类型；用 GC 日志、堆摘要、内存趋势关联；明确验证 | 先区分 heap、metaspace 与 native 压力。结合老年代回收后的基线、GC 日志及类直方图，按引用链核验嫌疑对象。 | https://docs.oracle.com/en/java/javase/21/gctuning/ |
| J09 | TECH | 进阶 | 缓存策略 | Cache Aside 的读写顺序是什么？如何处理短时间不一致？ | 数据库为事实源；写后失效；讨论并发窗口、过期与纠正 | 读 miss 回源填充；写事务提交后删除缓存。结合 TTL、监控与重建控制短时不一致；强一致读走数据库。 | https://learn.microsoft.com/azure/architecture/patterns/cache-aside |
| J10 | TECH | 基础 | 集合与相等 | 重写 equals 后为什么需要重写 hashCode，做缓存键时应注意什么？ | 相等对象哈希一致；键不应可变；哈希相同不代表相等 | 用决定业务相等的不可变字段生成哈希；避免键入表后改变这些字段，冲突后仍要检查 equals。 | https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Object.html |
| J11 | PROJECT | 基础 | 项目贡献 | 挑一个后端项目，讲你本人负责的接口和最大的工程取舍。 | 明确边界、自己的角色、备选方案和验证结果 | 说清接口面向谁、关键约束、亲手做的改动以及验证指标。能用压测或日志说明收益和代价。 | 项目复盘题库 |
| J12 | PROJECT | 进阶 | 数据建模 | 讲一个你设计的数据库表。有哪些约束和索引，怎么支持真实查询？ | 例举实体关系、唯一约束、索引来源与迁移策略 | 用核心查询反推键和索引，指出并发时由唯一约束兜底。变更先做兼容列与回填，再逐步收紧约束。 | https://www.postgresql.org/docs/current/ddl-constraints.html |
| J13 | PROJECT | 进阶 | 故障复盘 | 回顾一次你解决的后端故障。从线索到根因经过了哪些验证？ | 时间线、假设证伪、复现和防复发 | 先列出出现时间、监控变化与请求样本，再用可重放案例验证。给出修复、回归检查与上线后观测。 | 项目复盘题库 |
| J14 | PROJECT | 基础 | 自动化测试 | 你如何为一个核心服务设计测试？举例说明覆盖哪几类输入。 | 含正常输入、边界、依赖失败，讲清各层覆盖 | 纯规则写单测，仓库用真实数据库测事务和约束，接口测试覆盖合法请求、重复提交和依赖超时。 | https://docs.spring.io/spring-boot/reference/testing/index.html |
| J15 | SCENARIO | 进阶 | 幂等与重试 | 支付回调可能重复到达，而且处理过程可能重启。怎样避免重复发放权益？ | 稳定业务键、数据库唯一性、事务内状态，说明重试与可观测性 | 以事件或业务订单 ID 去重，在同一事务写处理记录和权益。重复事件返回已处理，超时后用状态查询或安全重试。 | https://www.postgresql.org/docs/current/sql-insert.html |
| J16 | SCENARIO | 进阶 | 异步任务 | 评估任务在写报告前进程退出，重启后怎么继续且只交付一个结果？ | 持久状态、租约或超时回收、结果唯一约束与同事务更新 | 队列状态落库，领取时加锁并记录版本和时间。重启回收过期任务，报告与完成状态在一个事务提交。 | https://www.postgresql.org/docs/current/sql-select.html |
| J17 | SCENARIO | 基础 | 接口设计 | 面试历史从几十条增到数十万条，你会如何分页和做筛选？ | 稳定排序、游标与索引、筛选边界 | 按创建时刻和唯一 ID 组成游标，用户和岗位放进筛选，设计对应复合索引并检查执行计划。 | https://www.postgresql.org/docs/current/queries-limit.html |
| J18 | BEHAVIOR | 基础 | 技术沟通 | 产品同学认为慢接口应立即加缓存，你有不同判断，会如何沟通？ | 描述共同目标、已有证据、短期动作与跟进 | 先复述用户影响，用监控数据说明定位结果和未知点。约定短期止损、验证期限与负责人。 | 沟通训练题库 |
| J19 | BEHAVIOR | 基础 | 协作复盘 | 讲一次你在团队中漏掉上线检查的经历，后续如何改进？ | 按情境、任务、行动和结果说明，明确个人承担与可验证改变 | 交代遗漏、影响和补救动作，说明如何将复查点写入自动化或发布清单，并跟踪下一次执行。 | 沟通训练题库 |
| J20 | BEHAVIOR | 基础 | 需求澄清 | 接到“系统必须很快”的需求，你怎样把它变成可验收指标？ | 询问场景、负载与指标；明确验收条件及例外 | 确认用户路径、并发与数据量，定义 P95、错误率、测试窗口和结果提供方，再与利益相关人确认。 | 沟通训练题库 |
