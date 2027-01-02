# 更新日志

本文件依据 Git 标签、版本发布提交及对应代码差异整理。每个版本均给出可回溯的发布锚点；标记为“升级必读”的版本包含已确认的 API 或包路径迁移。

## 2.2.0

> 升级路径：2.1.0 → 2.2.0 ｜ 主题：批量更新 / 批量删除增强 + Boot 3 / Boot 4 starter 分线 + 测试统一 JUnit 5

> 说明：乐观锁（`@Version`）曾在本版本开发过程中实现，经评估设计成熟度不足且实际场景较少，已撤回（代码、测试与文档均已移除），不在 2.2.0 交付范围。

> 版本号说明：本批变更原计划以 `2.1.1` 交付，因新增两条 starter 产品线（Boot 3 / Boot 4）与构建基线调整，改为 `2.2.0` 发布；`2.1.1` 未单独发布。本版本**不含破坏性变更**。

### 类型概览

| 维度 | 内容 |
|------|------|
| 新增特性 | `updateByIds` / `updateBatch` / `deleteBatch` 批量更新与批量删除 API；新增 `tiny-jdbc-boot3-starter`（Spring Boot 3.x / Java 17）与 `tiny-jdbc-boot4-starter`（Spring Boot 4.x / Java 17）starter 模块 |
| 兼容性 | ✅ 完全兼容，仅新增接口方法、`SqlAssembler.buildUpdateByIdsSql` 与两个新 starter 模块，不修改已有公共方法签名与语义 |
| 构建 | 新增 `jdk17-plus` profile（JDK 17+ 构建时纳入 4 个 Java 17 模块，JDK 8 构建自动跳过）；JDK 17+ 构建启用 `release=8` 防止 API 泄漏；根 pom 移除 slf4j / junit / freemarker 冗余锁定改由 BOM 管理，p6spy 版本下沉至 core |
| 测试 | 全仓库统一 JUnit 5（Jupiter）；新增 `BatchUpdateDeleteVerifyMain`（7 项）、`ExampleBatchUpdateDeleteTest`（4 项 H2）、`ExampleMysqlModeBatchSmokeTest`（2 项 H2 MySQL 模式）；`MysqlRealDbSmokeTest` 新增 `test22`（21→22 项）；新增 `TinyJdbcBoot3AutoConfigurationTest` / `TinyJdbcBoot4AutoConfigurationTest`（各 6 项，分别运行于 Boot 3.5.x / 4.1.x 真依赖下）；新增 `Example3FeatureMatrixTest` / `Example4FeatureMatrixTest`（各 8 项）与 `Example3StartupTest` / `Example4StartupTest`（各 1 项） |

### 新增特性

- **`updateByIds(Collection<? extends ID> ids, T entity)`**：按主键集合更新实体非空字段，生成
  `UPDATE ... SET 非空列=? WHERE id IN (?,...) [AND deleted = ?]`；主键、逻辑删除列、删除时间列的实体值不参与 SET；
  ids 为空 / 含 null、entity 为 null、无任何非空可更新字段时抛 `TinyJdbcException`。
- **`updateBatch` 系列**：
  - `int[] updateBatch(Collection<T> entities)`：默认忽略 null，使用运行时默认 `BatchMode`；
  - `int[] updateBatch(Collection<T>, boolean ignoreNulls)`：可指定是否忽略 null；
  - `int[] updateBatch(Collection<T>, boolean ignoreNulls, BatchMode mode)`：显式指定模式。
  - 逐实体按主键更新，返回数组与实体集合一一对应、每项为真实受影响行数（0 表示主键未命中，不抛异常）；
    `JDBC_BATCH` 使用同一 UPDATE SQL 调用 `batchUpdate`（要求各实体非 null 列集一致，否则抛异常并提示改用 `MULTI_VALUE`）；
    `MULTI_VALUE` 因标准 SQL 无多值 UPDATE 形态，退化为逐实体执行（允许各实体列集不同）。
  - 不提供内部事务边界：中途失败时已执行的行不会自动回滚，需要原子性由业务层加 `@Transactional`。
- **`deleteBatch(Collection<T> entities)`**：提取各实体主键后等价于 `deleteByIds(ids)`；逻辑删除实体转单条 UPDATE 并写 `delete_time`，
  物理删除执行单条 DELETE；只使用主键，不将其它字段作为条件；含 null 实体 / null 主键抛异常；不提供内部事务边界。
- **`SqlAssembler.buildUpdateByIdsSql(Class<?>, List<Object>, Object)`**：公开的 SQL 组装入口，便于单测与自定义执行。
- **新增 `tiny-jdbc-boot3-starter` / `tiny-jdbc-boot4-starter` 模块**：按 Spring Boot 版本分线的 starter 坐标。
  - `tiny-jdbc-boot3-starter`：基于 Spring Boot 3.5.x 编译验证（`spring-boot-dependencies` 3.x BOM），Java 17+；
  - `tiny-jdbc-boot4-starter`：基于 Spring Boot 4.1.x 编译验证（Boot 4 模块化设计，`JdbcTemplateAutoConfiguration`
    已迁移至 `spring-boot-jdbc` 模块，自动配置以 `afterName` 字符串声明顺序，不编译期绑死包名），Java 17+；
  - 两个模块均自带 `ApplicationContextRunner` 自动配置测试（各 6 项，H2 真执行），
    在构建期持续验证 tiny-jdbc 对 Boot 3 / Boot 4 的兼容性；
  - 业务实现全部复用 `tiny-jdbc-core`，Properties / AutoConfiguration 在各 starter 线独立维护（需同步修改）；
- **测试框架统一迁移至 JUnit 5（Jupiter）**：此前仓库为混用状态（`tiny-jdbc-example` 已用 Jupiter，其余模块用 JUnit 4），现全仓库 60 个测试文件统一为 Jupiter，无 JUnit 4 残留。
  - 依赖：7 个模块的 `junit:junit` 换为 `org.junit.jupiter:junit-jupiter`，版本由各线 Boot BOM 管理——
    Java 8 模块（core / boot-starter / codegen / example）为 **5.8.2**、boot3 线为 **5.12.2**、boot4 线为 **6.0.3**
    （JUnit 6 要求 Java 17，仅用于本身即 Java 17 的模块）；同一套 Jupiter API 跨这三个版本编译运行均已实测通过。
  - 迁移内容：`@Test` / `Assert` / `Assume` 换为 Jupiter 对应类型；`@Before`/`@After`/`@BeforeClass`/`@AfterClass`
    换为 `@BeforeEach`/`@AfterEach`/`@BeforeAll`/`@AfterAll`；**187 处断言的 message 参数由首位移到末位**
    （Jupiter 与 JUnit 4 的参数顺序相反），`Assumptions.assumeTrue` 同步调整。
  - 计数口径变化：core 由「263 项含 1 skip」变为「262 项 + 冒烟类整体 aborted」。原因是 JUnit 5 下
    `@BeforeAll` 内 `Assumptions` 失败会使整个测试类 aborted（surefire 显示 `Tests run: 0`），
    而 JUnit 4 记为 1 个类级 skip；**真实执行的方法数不变**，开启 `-Dtinyjdbc.smoke=true` 后冒烟 22 项仍全部执行通过。
- **新增 `tiny-jdbc-example3` / `tiny-jdbc-example4` 启动验证模块**：以真实 `SpringApplication.run` 启动方式
  分别验证 `tiny-jdbc-boot3-starter`（Boot 3.5.16 + Dragonwell 17）/ `tiny-jdbc-boot4-starter`（Boot 4.1.4 + Dragonwell 21）
  的自动配置装配与 H2 真实 CRUD（含自增主键回写——core 内存单测无法覆盖的行为）。
  - `Example3StartupTest` / `Example4StartupTest`（各 1 项）：启动 + 基础 CRUD；
  - `Example3FeatureMatrixTest` / `Example4FeatureMatrixTest`（各 8 项）：覆盖 Spring 5→6/7 最易出现差异的
    类型转换链路（`TableRowMapper` 依赖 `BeanWrapperImpl` + `DefaultConversionService`）——`BigDecimal` / `LocalDateTime` 往返，
    以及条件构造器与 count、分页方言真实执行、`batchInsert` 两种 `BatchMode`、`updateByIds` / `updateBatch`、
    逻辑删除写入 `deleted` 与 `delete_time`、`deleteBatch`、SQL 构造器 `logicDelete()` 边界；
  - 两个示例模块与既有 `tiny-jdbc-example` 一致配置为**不发布**（跳过 deploy / source / javadoc / gpg / central-publishing）。
- **根 pom 移除 `slf4j-api` 的显式版本锁定（修复项）**：原先锁定的 1.7.36 是冗余的（Boot 2.7.18 BOM 自身即管理该版本），
  但会压过子模块的 Boot 3/4 BOM import，导致继承父 pom 的 Java 17 模块 Logback 无法启动。
  移除后 Boot 2 线版本不变（仍由 BOM 管理 1.7.36），Boot 3/4 线由各自 BOM 管理（2.0.x），无需任何模块单独覆盖。
  注意：`dependencyManagement` 不随依赖传递，外部使用者不受此问题影响；此修复只影响本仓库 reactor 内模块。
  注意：`dependencyManagement` 不随依赖传递，外部使用者不受此问题影响；此修复只影响本仓库 reactor 内模块。
  - 构建约定：两个模块以 `release 17` 编译，仅在 JDK 17+ 构建时由父 pom 的 `jdk17-plus` profile 纳入 reactor，
    JDK 8 日常构建自动跳过；发布时使用 JDK 17+ 执行 `mvn deploy` 可与既有模块同 `${revision}` 齐发。

### 用法边界与已知限制

- **批量操作无事务边界**：`updateBatch` / `deleteBatch` / `updateByIds` 与 `batchInsert` 一样不提供内部事务；
  中途异常或部分主键未命中不会自动回滚，需要原子性请由业务层加 `@Transactional`。
- **`updateBatch` 的 `MULTI_VALUE` 模式**：UPDATE 标准 SQL 没有多值 VALUES 语法，该模式退化为逐实体执行
  （允许列集不同，但没有批量往返优化）；两种模式返回数组均为逐实体真实受影响行数，元素 0 表示主键未命中。
- **`updateBatch` 的 `JDBC_BATCH` 模式**：要求集合内实体在 `ignoreNulls` 下生成的 SET 列一致，否则抛异常；
  列集不一致的场景请使用 `MULTI_VALUE` 或先统一非空字段。
- **`updateByIds` 只更新非空字段**：null 字段不参与 SET；主键、逻辑删除列、删除时间列即使实体有值也会被忽略。
- **`deleteBatch` 只按主键删除**：不读取实体其它非空字段作为 WHERE 条件，也不校验实体版本值。

### 测试

- `BatchUpdateDeleteVerifyMain`（7 项）：`buildUpdateByIdsSql` SQL 文本/参数顺序/空集合与 null 主键校验；
  `updateByIds` 执行；`updateBatch` `JDBC_BATCH` 批量执行 / 列不一致拒绝 / 返回 0 不抛异常；
  `updateBatch` `MULTI_VALUE` 逐条执行 / 允许不同列集 / 0 行原样返回；`deleteBatch` 逻辑删除（`delete_time` 写入）与物理删除、非法入参校验。
- `ExampleBatchUpdateDeleteTest`（4 项 H2 真实执行）：`updateByIds` 非空字段更新与未提供字段保持；`updateBatch` `JDBC_BATCH` 成功 / 列不一致拒绝 / 未命中返回 0；
  `updateBatch` `MULTI_VALUE` 不同列集；`deleteBatch` 逻辑删除与 `delete_time` 写入。
- `ExampleMysqlModeBatchSmokeTest`（2 项 H2 MySQL 兼容模式冒烟）：`updateByIds` + 两种 `updateBatch`；`deleteBatch` 逻辑删除。
- `MysqlRealDbSmokeTest`（21→22 项，`-Dtinyjdbc.smoke=true`）：新增 `test22BatchUpdateAndDeleteAgainstRealMysql`
  （`updateByIds`、`updateBatch` 两种模式、未命中返回 0、`deleteBatch` 逻辑删除，使用临时表 `tiny_jdbc_smoke_logic_user`）。

### 验证

- 全 reactor 测试通过：core 263 项（含 1 项真库冒烟按 `Assume` 跳过）、starter 8 项、codegen 27 项、example 51 项。
- **MySQL 真库冒烟已执行**：`MysqlRealDbSmokeTest` 22 项（`-Dtinyjdbc.smoke=true`）在本机 MySQL 5.7 上全部通过，
  操作临时表 `tiny_jdbc_smoke_logic_user`（跑完即 DROP）；Oracle / PostgreSQL / SQL Server 等方言仍仅通过 SQL 文本断言。
- H2 真实执行覆盖：example 的 `ExampleBatchUpdateDeleteTest`、`ExampleMysqlModeBatchSmokeTest` 共 6 项通过。

---

## 2.1.0

> 升级路径：2.0.4 → 2.1.0（含未单独发布的 2.0.5 变更） ｜ 主题：逻辑删除（乐观锁、批量更新/删除增强待续）

### 类型概览

| 维度 | 内容 |
|------|------|
| 新增特性 | `@LogicDelete` 注解：实体级逻辑删除，DAO 与条件构造器自动改写 SQL（含 `deleteTimeField` 逻辑删除时间字段）；`SQL.logicDelete()`：SQL 构造器显式 opt-in |
| 兼容性 | ✅ 完全兼容，仅新增注解、元数据字段与 `Criteria.addLogicDeleteCondition` / `hasUserCondition`，不修改已有公共方法签名与语义 |
| 测试 | 新增 `CrudSqlMatrixVerifyMain`（3 项测试 / 50 场景 SQL 矩阵）、`LogicDeleteVerifyMain`（25 项）、`ExampleLogicDeleteTest`（18 项 H2 真实执行）、`ExampleMysqlModeLogicDeleteSmokeTest`（2 项 H2 MySQL 模式冒烟）与 `ExampleLogicDeleteWebSmokeTest`（1 项 Web 端到端）；全 reactor 通过 |

### 新增特性

- **`@LogicDelete` 逻辑删除**：标注在实体字段上（每实体最多一个），默认 `value = "1"`（已删除）、`notDeleteValue = "0"`（未删除）。注解值按字段类型自动转换为 `Integer` / `Long` / `Short` / `Boolean` / `BigDecimal` / `String` 等（复用 `ConvertUtils.convert`），参数化绑定，不做字符串拼接；`Boolean` 字段下 `"1"` 视为 `true`、`"0"` 视为 `false`。
  - **自动改写规则**（仅对声明了 `@LogicDelete` 的实体生效）：
    - `insert` / `batchInsert`：逻辑删除列始终写入 `notDeleteValue`，不受 `ignoreNulls` 影响，并把该值回写到实体字段；
    - `selectById` / `selectByIds` / `select(entity)` / `select(criteria)` / `selectCount` / `paginate`：自动追加逻辑删除过滤，形如 `WHERE (原有条件) AND deleted = notDeleteValue`；
    - `updateById` / `update(criteria)` / `update(lambdaCriteria)`：同上；`updateById` 跳过逻辑删除字段，防止通过实体覆盖删除标记；三者均无法恢复已删除行；
    - `deleteById` / `deleteByIds` / `delete(entity)` / `delete(criteria)`：转为 `UPDATE ... SET deleted = value[, delete_time = 当前时间] WHERE (原有条件) AND deleted = notDeleteValue`。
  - **用户条件整体加括号**：逻辑删除条件固定以 `AND` 追加，若不包裹用户条件，`a = ? OR b = ?` 会因 `AND` 优先级更高变成 `a = ? OR (b = ? AND deleted = ?)`，已删除数据仍会被查出来 / 更新到；空条件构造器的 `update` / `delete` 依然被拒绝（逻辑删除条件不能替代用户条件）。
  - **参数顺序**：保持 SET → WHERE → 逻辑删除 → HAVING；同一条件构造器被 count 与 data 复用时逻辑删除条件只追加一次（`Criteria.addLogicDeleteCondition` 幂等）。
  - **用法边界**：`BaseDao` / `SqlAssembler` 入口自动改写；`SQL` 构造器默认不改写，可显式调用 `logicDelete()` 开启（仅单表 select/update/delete）；`JdbcTemplateHelper` 原生 SQL 不自动改写，需要自行在 WHERE 中加 `deleted = 0`；恢复已删除记录请用 SQL 构造器（不调用 `logicDelete()`）或原生 SQL。
  - **设计取舍**：未引入全局 `tiny-jdbc.logic-delete-value` 配置——`SqlAssembler` 为静态无状态设计，引入全局配置会破坏 2.0.x 的上下文隔离模型；每个实体通过注解显式声明删除值，语义更清晰。
- **`@LogicDelete(deleteTimeField = "...")` 逻辑删除时间**：在 `@LogicDelete` 上指定逻辑删除时间字段名（Java 字段名，每个实体一个），逻辑删除（delete 转为 UPDATE）时同步把该字段更新为当前时间。
  - 支持类型：`LocalDateTime`（`now()`）、`java.util.Date`（`new Date()`）、`Long`（毫秒时间戳）、`Integer`（秒时间戳）；字段不存在、与逻辑删除字段相同、标在 `@Column(exist = false)` 字段上、或类型不支持，解析元数据时均抛 `TinyJdbcException`。
  - 仅 5 条删除路径写入删除时间：`deleteById` / `deleteByIds` / `delete(entity)` / `delete(criteria)` / `delete(lambdaCriteria)`，SET 参数顺序为 `deleted 值 → 删除时间值 → WHERE 参数`。
  - `updateById` 跳过该字段（与 `deleted` 一样由框架维护，不从实体覆盖）；`insert` 按普通列写入（通常为 NULL）。
  - 每次删除取当前时刻，不在解析期缓存。
- **`SQL` 构造器的逻辑删除过滤（显式 opt-in）**：`SQL.table(User.class).select().where(...).logicDelete()` 会把用户条件整体加括号后追加 `AND deleted = ?`（与 `BaseDao` 行为一致），`update()` / `delete()` 同理；**不调用则保持原行为**（可用于查询已删除数据，也可用于恢复已删除记录）。
  - 仅支持**单表** `SELECT` / `UPDATE` / `DELETE`；遇到 JOIN、UNION、`from(subQuery)`、`INSERT` / `REPLACE` 直接抛 `TinyJdbcException`，不做猜测性改写。
  - 带表别名时用 `别名.列名` 限定；字符串表名（`SQL.table("t_user")`）与无 `@LogicDelete` 的实体调用即抛异常；`update` / `delete` 仍要求调用方给出 WHERE（不因 `logicDelete()` 放行全表）。
  - `delete()` 仍是物理 `DELETE`：`logicDelete()` 只追加过滤条件，不会改成软删除。

### 已知限制

- **无法通过任何 DAO 更新入口恢复已删除记录**：`updateById` 始终跳过逻辑删除字段与删除时间字段，即使实体把 `deleted` 设回 `0` 也不会写回（不报错、但字段不更新；若实体除主键外只有该字段，会抛 `updateColumns can not null`）；`update(criteria)` / `update(lambdaCriteria)` 虽然可以 `set("deleted", 0)`，但 WHERE 仍会追加 `AND deleted = notDeleteValue`，已删除行被过滤掉，实际更新 0 行。恢复请用 SQL 构造器（不调用 `logicDelete()`）或原生 SQL，并同步清理 `deleteTimeField` 列。
- **`@LogicDelete` 只能标在持久化字段上**：标在 `@Column(exist = false)` 字段上会抛 `TinyJdbcException`（此前会静默失效）。
- **`insert` / `batchInsert` 总是写入 `notDeleteValue`**：无法通过实体「插入即已删除」，需要该语义只能用原生 SQL；写入后会同步回写到实体字段。
- **`truncate` 不参与逻辑删除**：仍是物理清空（DDL）。
- **逻辑删除时间字段（`deleteTimeField`）的 `Integer` 类型是秒级时间戳**（2038 年溢出）、`Long` 为毫秒；精度或年限有要求时用 `LocalDateTime` / `Date`。该字段由框架在删除时维护，`updateById` 会跳过它（不会从实体覆盖删除时间）。

### 测试

- `CrudSqlMatrixVerifyMain`（3 项 @Test / 50 场景）：逐条精确断言 SQL 文本与参数顺序并打印输出——A 组 01–20 为无逻辑删除实体基线，B 组 21–40 覆盖逻辑删除写/读/删全路径（含 OR 包裹、嵌套 group、HAVING 交错、deleteTime、插入回写），C 组 41–50 覆盖全表保护、Criteria 复用幂等与 String/Boolean 自定义删除值。纯内存断言，不连数据库。
- `LogicDeleteVerifyMain`（25 项）：覆盖 `SqlAssembler` 全部 `build*` 方法、参数顺序（含 HAVING 交错、count 与 data 复用幂等）、自定义删除值、字段类型转换、多注解/非法值校验、无注解实体不变；并补 `OR` 条件包裹（select / count / update / delete 四路径）、嵌套 group、空条件构造器被拒、`@Column(exist = false)` 上标注解被拒、**分组统计 + HAVING + ORDER BY + LIMIT 下 `deleted` 条件位置**（WHERE 段末尾、GROUP BY 之前）、**`SQL` 构造器 `logicDelete()`：单表 select/update/delete、表别名限定、未调用时行为不变、JOIN/UNION/FROM 子查询/INSERT/字符串表名/无注解实体一律抛异常、update/delete 仍要求 WHERE**，以及 **`@LogicDelete(deleteTimeField = "...")`：5 条删除路径的 `delete_time=?` 与参数顺序、4 种支持类型（LocalDateTime / Date / Long / Integer）、`updateById` 跳过时间字段、字段不存在 / 与逻辑删除字段相同 / `exist = false` / 不支持类型抛异常**。
- `ExampleLogicDeleteTest`（18 项）：H2 内存库真实执行，覆盖全部读写入口、软删除后 count/exists/paginate 一致性、HAVING 交错参数顺序、SQL 构造器边界、更新路径只影响未删除行、批量插入默认未删除，**真实执行验证 `OR` 条件不会越过逻辑删除过滤**、**分组统计 + HAVING + ORDER BY + LIMIT 与分组分页在逻辑删除下的一致性**、**`SQL` 构造器 `logicDelete()` 真实执行（不调用 2 行 / 调用后 1 行、update 只命中未删除行、delete() 仍是物理删除）**，以及 **`deleteTimeField`：`deleteById` / `delete(criteria)` 后 `delete_time` 被写入、未删除行为 NULL**；本轮补充插入后实体回写 `deleted=0`、`SQL.logicDelete()` 条件子查询与 OR + GROUP BY + HAVING + ORDER BY + LIMIT 真库执行、`logicDelete().delete()` 物理删除对照、`updateById` 不覆盖 `delete_time`、`delete(entity)` / `deleteByIds` / `delete(lambda)` 写入删除时间。
- `ExampleMysqlModeLogicDeleteSmokeTest`（2 项）：独立 H2 MySQL 兼容模式内存库，验证 OR 包裹、空条件保护、删除时间与 `SQL.logicDelete()` 子查询/物理删除对照。
- `ExampleLogicDeleteWebSmokeTest`（1 项）：MockMvc 端到端 POST → GET → DELETE → GET/PUT 验证，并用原生 SQL 确认数据库行仍在且 `deleted=1`。
- `LogicDeleteController` 与 `ExampleWebSmokeTest` 同步补充 `/logic-users` 只读接口冒烟。连续 3 轮重复执行 example 模块无状态污染；反向禁用 `deleteById` 的逻辑删除分支后 core 3 项、example 5 项测试立即失败。

### 验证

- 全 reactor 测试通过：core 256 项（含 1 项真库冒烟按 `Assume` 跳过）、starter 8 项、codegen 27 项、example 45 项。
- 逻辑删除在 H2 内存库完成真实执行验证（含 `OR` 条件过滤场景）。
- **MySQL 真库冒烟已执行**：`MysqlRealDbSmokeTest`（21 项，`-Dtinyjdbc.smoke=true`）在本机 MySQL 上全部通过，其中 `test21LogicDeleteAgainstRealMysql` 覆盖软删除可见性、`OR` 条件不查出 / 不更新已删除行（P0-1）、空条件构造器被拒（P0-2）、`deleteTimeField` 在全部 5 条删除路径上的 `delete_time` 写入，操作对象为独立的临时表 `tiny_jdbc_smoke_logic_user`（跑完即 DROP）。
- Oracle / PostgreSQL / SQL Server 等方言仍仅通过 SQL 组装断言，未在对应真库执行。

---

## 2.0.5（未单独发布，变更已并入 2.1.0）

> 升级路径：2.0.4 → 2.0.5 ｜ 主题：测试与验证补强 + 现有功能优化

### 类型概览

| 维度 | 内容 |
|------|------|
| 稳定性修复 | `SQL.toSqlProvider()` 无状态单次渲染，消除框架内部 13 处重复渲染 |
| 测试 | 新增 starter 自动配置测试、codegen 边界测试、SQL 单次渲染测试、雪花 ID 并发测试、H2 单次渲染冒烟；core / starter / codegen / example 全量通过 |
| 兼容性 | ✅ 完全兼容，未修改已有公共方法签名与语义 |

### 稳定性修复

- **`SQL` 无状态单次渲染**：`SQL.toSql()` 与 `getParameters()` 此前各自调用一次 `render()`，框架内部 13 处同时需要 SQL 与参数的入口因此重复渲染。新增 `SQL.toSqlProvider()` 一次性返回 SQL 文本与参数列表，由 `AbstractSqlSupport`（6 处）与 `JdbcTemplateHelper`（7 处）调用；**不引入任何缓存状态与失效逻辑**，每次调用均按当前状态重新渲染，链式追加条件后天然正确，UNION 管道亦无需特判。

### 测试

- **starter 自动配置测试**：新增 `TinyJdbcAutoConfigurationTest`（8 项），以 `ApplicationContextRunner` 覆盖默认 Bean 装配、用户自定义 Bean 覆盖、`@ConditionalOnMissingBean`、属性绑定、`spring.factories` 与 `AutoConfiguration.imports` 一致性、多上下文隔离及缺失数据源跳过；starter 模块不再出现 `No tests to run`。
- **codegen 边界测试**：新增 `CodegenConfigBoundaryTest`（3 项），覆盖空 `includeTables` 与 `excludeTables`、无主键/联合主键校验、`DatabaseMeta.getColumns` 的 JDBC 通配符转义。
- **core 新增**：`SqlSingleRenderVerifyMain`（4 项，单次渲染一致性、链式追加与 UNION 管道）、`SnowflakeIdVerifyMain` 补 8 线程 × 500 次并发生成唯一性测试。
- **H2 真实执行冒烟**：新增 `ExampleSqlRenderSmokeTest`（1 项），在 H2 内存库上验证 `toSqlProvider()` 与真实查询结果一致；Web 冒烟接口同步覆盖。
- **真库验证矩阵**：README 新增「真库验证矩阵」，明确 `MysqlRealDbSmokeTest` 的 `-Dtinyjdbc.smoke=true` 运行方式、示例模块 MySQL profile 与「方言真库仅手工验证」的边界。
- **文档清理**：`CHANGELOG.md` 中 2.0.2 章节的 15 处「`（待发布）`」标记订正为「`（2.0.2）`」；删除空目录 `id/idimpl`。

### 验证

- 全 reactor `mvn clean test` 通过：core 228 项（含 1 项真库冒烟按 `Assume` 跳过）、starter 8 项、codegen 27 项、example 24 项。
- `SQL.toSqlProvider()` 既通过内存 SQL 组装断言（单次渲染一致性、链式追加、UNION 管道），也在 H2 内存库上完成真实执行冒烟；其它数据库方言的真实执行仍以维护者真库验证为准。

---

## 2.0.4

> 升级路径：2.0.3 → 2.0.4 ｜ 主题：SQL Server 分页支持 + 代码生成器能力增强

### 类型概览

| 维度 | 内容 |
|------|------|
| 新增特性 | SQL Server 分页（普通 URL 统一识别为 `SQLSERVER`，`OFFSET/FETCH`）；代码生成器 6 项配置（排除表、前后缀剥离、列忽略、覆盖备份、类名格式、自动填充注释） |
| 破坏性变更 | 移除 `DbType.SQLSERVER_2005` |
| Bug 修复 | `or(consumer)` 连接符与 OR 状态残留、HAVING 参数顺序、`delete(criteria)` 误绑 SET、分页 COUNT 误带 `ORDER BY`、自增主键参数绑定与异常提示、代码生成器 3 项 |
| 优化 | 统计拦截器日志按需拼接、`statInterceptor` 允许覆盖、动态 dbType 日志降级 |
| 测试 | 新增 4 个验证类并补充 10 个既有验证类；core 全量 221 项通过 |

### ⚠️ 破坏性变更（升级必读）

- **移除 `DbType.SQLSERVER_2005`（`39c960a`）**：枚举值整体删除，`tiny-jdbc-core` 中不再存在。直接引用该常量的代码会编译失败，改用 `DbType.SQLSERVER`。
  - **移除原因**：SQL Server 分页现在统一走 `SQLSERVER` 的 `OFFSET/FETCH` 实现；`SQLSERVER_2005` 名字所指的 2005/2008 本身不支持 `OFFSET/FETCH`，保留它只会产生「能识别但不能分页」的误导性枚举。
  - **影响面**：仅在代码中显式写了 `DbType.SQLSERVER_2005` 的项目受影响。若通过配置项写了 `tiny-jdbc.db-type=sqlserver_2005`，该字符串会被 `DbType.getDbType()` 归入 `OTHER`，并在分页时因「不支持分页」抛 `TinyJdbcException`，需改为 `sqlserver`。

### 新增特性

#### SQL Server 分页（`39c960a`）

- **普通 SQL Server URL 不再被判定为不支持分页**：`DbTypeUtils` 此前把 `jdbc:sqlserver://`、`jdbc:microsoft:` 识别为 `SQLSERVER_2005`，而该枚举不属于任何分页方言 family，识别结果直接导致分页抛异常；只有 `jdbc:sqlserver2012:` 前缀才会识别为 `SQLSERVER`。现两条路径统一返回 `SQLSERVER`，由 `Oracle12cPageHandleImpl` 生成 `OFFSET ? ROWS FETCH NEXT ? ROWS ONLY` 分页。
- **数据库版本要求**：`OFFSET/FETCH` 需 **SQL Server 2012 及以上**。2005/2008 不支持该语法，此类环境需自行注册 `IPageHandle`。
- **原 SQL 必须带 `ORDER BY`**：`OFFSET/FETCH` 是 SQL Server 的硬性语法要求，条件构造器需显式调用 `orderBy`，否则数据库直接报错。
- **COUNT 语句**沿用 `SELECT COUNT(*) FROM ( ... ) TEMP` 包装，`ORDER BY` 与 `last()` 不会被带入。
- README「支持数据库」章节已同步改写，并新增「多数据源与分页方言边界」说明（`7afe29b`）。

#### 代码生成器能力增强（`f5abb56` / `44a3548`）

- **表过滤**：新增 `excludeTables`，优先级高于 `includeTables`（此前只能通过 `includeTables` 白名单逐个挑选）。
- **类名前后缀剥离**：新增 `tablePrefixes` / `tableSuffixes`，生成类名前按配置剥离表前缀/后缀再转驼峰，大小写不敏感、命中首个即止。
- **列忽略**：新增 `ignoreColumns`（精确匹配）与 `ignoreColumnPrefixes`（前缀匹配），均大小写不敏感，生成实体时跳过这些列。
- **文件覆盖策略**：新增 `fileOverride`，默认 `false`（跳过已存在文件，保留用户手改内容）；设为 `true` 时先把原文件备份为 `.java.bak` 再覆盖，避免手改丢失。
- **类名格式自定义**：新增 `formatEntityName`（默认 `%s`）/ `formatDaoName`（默认 `%sDao`），格式串必须包含 `%s` 占位符，否则抛 `IllegalArgumentException`。
- **自动填充字段注释**：生成实体时识别审计字段（`resolveFillStage`），在字段注释中追加「自动填充：由 `AuditMetaObjectHandler` 赋值，无需手动设置」，避免使用方对审计字段重复赋值。

### Bug 修复

- **`or(consumer)` 嵌套条件误用 AND 连接及 OR 状态残留（`1cc0577`）**：`or(Consumer)` 此前硬编码 `" OR "` 并手动把 `nextIsOr` 复位，该嵌套块与前一条件之间的连接符因此不受状态机控制，复位时机也与 `getConditionPrefix()` 不一致，OR 状态可能泄漏到后续不相关条件。现改为置位 `nextIsOr = true` 后统一由 `getConditionPrefix()` 生成连接符并复位，字符串版与 Lambda 版同步修改。
- **HAVING 参数绑定顺序错误（`57a66d4`）**：此前 HAVING 参数与 WHERE 参数混在同一个列表，实际顺序取决于 `having()` 与 `eq()` 的调用先后，与 SQL 渲染顺序不一致时就会错位绑定。现新增独立 `havingParameters`，`getConditionParameters()` 按「WHERE → HAVING」的渲染顺序合并，不再受调用顺序影响。
- **`delete(criteria)` 误绑定 SET 参数（`5f544cb`）**：删除场景此前取 `criteria.getParameters()`（含更新 SET 值），导致 WHERE 占位符与实际参数错位。现改用 `getConditionParameters()`，只绑定条件参数。
- **条件构造器分页 COUNT 误带 `ORDER BY` / `last()`（`3c248e2`）**：`paginate(criteria)` / `paginate(lambda)` 此前把数据查询 SQL 直接包进 COUNT 子查询，`ORDER BY`、`last()` 一并被带入（部分数据库不允许子查询内出现 `ORDER BY`，且属无谓开销）。现新增 `paginateByCriteria`，COUNT 与数据 SQL 分别由 `buildSelectCount*CriteriaSql` 与 `buildSelect*CriteriaSql` 生成。
- **自增主键 insert 参数绑定不统一（`3247325`）**：需要回写自增主键的 insert 此前以 `ps.setObject(i + 1, arg)` 手写绑定，与普通 insert 走的 Spring 绑定逻辑不一致，`null`、日期、LOB、`SqlParameterValue` 等类型的处理存在差异。现统一改用 `ArgumentPreparedStatementSetter`。
- **自增主键异常提示完善（`3247325`）**：无生成键或注入实体字段失败时，异常信息明确写出「INSERT 已执行、数据可能已提交」，避免调用方误以为失败即回滚；同时不再对多列键做猜测性取值，交由 Spring 原生 `getKey()` 报错。
- **代码生成器主键类型 import 缺失（`52d9277`）**：DAO 模板缺少主键类型的 import，生成后需手工补全。现按 `TypeUtils.needImport` 收集并输出 import 块。
- **代码生成器表名通配符未转义（`52d9277`）**：`DatabaseMetaData.getColumns` 的 `tableNamePattern` 未转义 `_` 与 `%`，表名含下划线时会被当作通配符匹配到其它表。现按 `getSearchStringEscape()` 转义后再查询。
- **非 Lombok 实体缺少访问器（`52d9277`）**：`enableLombok=false` 时生成的实体没有任何 getter/setter，ORM 无法读写字段。现按列生成访问器。

### 优化

- **统计拦截器日志按需拼接（`76c25af`）**：`StatInterceptor` 的 `debug` 日志与耗时 `info` 日志此前无条件执行参数拼接（`SqlUtils.replaceSqlParams` 会做字符串替换），日志级别未开启时属于纯开销。现统一补 `isDebugEnabled()` / `isInfoEnabled()` 判断。
- **`statInterceptor` 允许用户覆盖（`76c25af`）**：自动配置的该 Bean 补充 `@ConditionalOnMissingBean(SqlInterceptor.class)`，用户自定义 `SqlInterceptor` 不再导致启动失败，与「Starter 默认 Bean 必须可覆盖」的约定对齐。
- **动态 dbType 日志降级（`65663e9`）**：`PageHandleFactory` 中「本次分页识别到的 dbType」日志由 `info` 调整为 `debug`，避免 `open-runtime-db-type=true` 时刷屏。
- **README 补充多数据源与分页方言边界（`7afe29b`）**：说明 `open-runtime-db-type` 两个取值的行为差异、识别依据（JDBC URL 前缀，而非 `getDatabaseProductName()`）、方言不匹配的四种场景，以及「路由 key 需在进入事务前设置、事务内切库无效」等约束。

### 升级检查清单

- [ ] 全局搜索 `SQLSERVER_2005`，改为 `DbType.SQLSERVER`；检查 `tiny-jdbc.db-type` 配置是否写了 `sqlserver_2005`。
- [ ] SQL Server 分页场景确认数据库版本 ≥ 2012，且查询显式带 `orderBy`（`OFFSET/FETCH` 的硬性要求）。
- [ ] 复核使用 `or(consumer)` 的查询，确认嵌套块与前一条件的连接符符合预期。
- [ ] 复核同时使用 WHERE 与 HAVING 的查询（尤其分页），确认占位符个数与参数列表一致。
- [ ] 复核 `delete(criteria)` 调用，确认 WHERE 参数不再误绑 SET 值。
- [ ] 如自定义了 `SqlInterceptor`，确认与自动配置的 `statInterceptor`（`sql-stat-enabled=true` 时注册）不冲突。
- [ ] 重新执行代码生成，核对类名前后缀剥离、忽略列、import 块与访问器输出。

### 兼容性说明

| 用户侧能力 | 兼容性 |
|------------|--------|
| 基于 `BaseDao` 的常规 CRUD 调用 | ✅ 完全兼容 |
| `DbType.SQLSERVER_2005` | ❌ 已移除，改用 `DbType.SQLSERVER` |
| `jdbc:sqlserver://` 分页 | ✅ 新增支持（需 2012+ 且原 SQL 带 `ORDER BY`） |
| `jdbc:sqlserver2012:` 前缀 | ✅ 识别结果仍为 `SQLSERVER`，行为不变 |
| 代码生成器既有调用 | ✅ 兼容，新增配置项默认值保持原行为（`fileOverride=false`、格式串为 `%s` / `%sDao`） |
| 自定义 `SqlInterceptor` | ✅ 现可覆盖自动配置 Bean |

---

## 2.0.3

> 升级路径：2.0.2 → 2.0.3 ｜ 主题：SQL 构造 DSL 安全加固（AUDIT_REPORT.md 第三章 15 条）

### 类型概览

| 维度 | 内容 |
|------|------|
| 破坏性变更 | 操作符白名单、`FuncBuilder` 字符串参数按列引用校验、`FuncExpr.of(String)` 收紧、`eq(col, null)` 归一为 `IS NULL`、非 CROSS JOIN 强制 ON、**移除 `IdUtils`**、**`selectByIds`/`deleteByIds` 入参改为 `Collection<? extends ID>`** |
| 安全加固 | 收敛为三个校验闸门（操作符白名单 / 标识符校验 / 原始片段信任模型），同时关闭审计未点名的约 40 个同类注入点 |
| 稳定性修复 | 空条件组、UNION 自引用、IN 集合快照、`GROUP_CONCAT` 分隔符、`limit`/`offset` 负数、`IdGeneratorInterface` 默认方法空上下文 NPE |
| 新增 API | `SqlOperatorUtils`、`RawSql` 版本的操作符重载、`FuncBuilder.raw(RawSql)`、`FuncExpr.of(RawSql)`、`SqlIdentifierUtils.checkFunctionName` |
| 测试 | 新增 `SqlDslSecurityVerifyMain`（23 项）、`IdGeneratorVerifyMain` 补充 7 项（空上下文与生成器入口回归）、新增 `ByIdsCollectionVerifyMain`（4 项）；core 全量 213 项通过 |

### ⚠️ 破坏性变更（升级必读）

本章节的共同主题是：**字符串参数不再被默认为「受信 SQL」**。此前多个入口把调用方传入的字符串原样拼进 SQL，这既是注入面，也让「列名」与「自由表达式」两种语义混在一起。现在二者被显式区分：

| 语义 | 用法 |
|------|------|
| 列引用（受校验） | 直接传 `String`，如 `col("u.name")`、`and("a.id", "=", 1)` |
| 自由表达式（不受限） | 用 `RawSql.wrap("...")` 显式授权，如 `FuncBuilder.raw(RawSql.wrap("price * qty"))` |

- **操作符白名单（`SimpleCondition` / `SubQueryCondition` / `Join.on|and` / `ConditionGroup.and` / `SQL.on`）**：操作符不再原样拼接，只接受白名单内的运算符。比较类白名单：`=`、`<>`、`!=`、`>`、`<`、`>=`、`<=`、`<=>`、`LIKE`、`NOT LIKE`、`REGEXP`、`NOT REGEXP`、`RLIKE`、`NOT RLIKE`、`SOUNDS LIKE`；子查询类：`IN`、`NOT IN`、`EXISTS`、`NOT EXISTS` 及上述比较符。输入会先规范化（去首尾空白、折叠内部空白、`Locale.ROOT` 转大写）后再渲染，因此**生成的 SQL 中操作符一律为大写**（`and("a", "like", …)` 现在输出 `a LIKE ?` 而非 `a like ?`；`"not  like"` 这类多空格写法会被修正为 `NOT LIKE`，此前会拼出非法 SQL）。白名单外的方言运算符需改用新增的 `RawSql` 重载：`and("a.flag", RawSql.wrap("&"), 1)`。
- **⚠️ 新增 `RawSql` 重载带来的编译期歧义**：由于 `and/on` 同时存在 `(String, String, Object)` 与 `(String, RawSql, Object)`，把**字面量 `null`** 作为操作符传入（`and("a", null, 1)`）会因两个重载都无法确定而编译失败。这种写法本身无意义（此前会拼出 `a null ?`），但升级时若遇到该编译错误，请显式转型：`and("a", (String) null, 1)`，或改用 `isNull` / `isNotNull`。
- **`FuncBuilder` 字符串参数按列引用校验**：`col` / `count` / `sum` / `avg` / `max` / `min` / `upper` / `dateFormat` / `distinct` / `concat` … 等约 40 个方法的 `String` 参数此前直接原样拼接，现一律按列引用白名单校验。`count("a + b")` 这类自由表达式会抛 `TinyJdbcException`，需改为 `FuncBuilder.count(FuncBuilder.raw(RawSql.wrap("a + b")))`。
- **`caseWhen` / `_if` 等「表达式位」不再接受裸字符串**：`FuncBuilder.caseWhen("status = 1", ...)`、`FuncBuilder._if("1=1", ...)` 这类写法（`String` 曾被文档描述为「裸 SQL」）现会报错，需改为 `RawSql.wrap("status = 1")`，或传入 `FuncExpr` / `FuncBuilder.col(...)`。这是本次最容易踩到的一条。
- **`FuncExpr.of(String)` 弃用并收紧**：只接受列引用，自由表达式改用新增的 `FuncExpr.of(RawSql)`。方法已标 `@Deprecated`，计划在 2.1.0 移除。
- **`eq(col, null)` / `notEq(col, null)` 归一为 `IS NULL` / `IS NOT NULL`**：此前生成 `= ?` 并绑定 `null`（三值逻辑恒不匹配），现直接产出 `IS NULL` / `IS NOT NULL` 且**不再产生参数**，SQL 文本与参数个数都会变化。通用入口 `and(col, "=", null)`、`and(col, "!=", null)` 同样归一；其它运算符（如 `> null`）无意义，直接抛异常。
- **非 `CROSS JOIN` 必须至少有一个 ON 条件**：`leftJoin("u", "u")` 而不调 `on(...)` 会在渲染期报错（此前生成 `LEFT JOIN u u` 这种非法 SQL），需要「无 ON」请改用 `crossJoin`。
- **`limit` / `offset` 拒绝负数**（此前生成 `LIMIT -1` 非法 SQL）；`limit(0)` 仍然合法。
- **`GROUP_CONCAT` 分隔符输出变化**：`groupConcat(field, separator)` 由原样拼接 `GROUP_CONCAT(name, SEPARATOR ,)` 改为 `GROUP_CONCAT(name SEPARATOR ',')`。这里一并修掉两个问题：分隔符未加引号（不可执行），以及 `SEPARATOR` 前多了一个逗号——按 MySQL/MariaDB 语法 `GROUP_CONCAT([DISTINCT] expr [,expr ...] [ORDER BY ...] [SEPARATOR str_val])`，`SEPARATOR` 前**没有**逗号（逗号表示「按行拼接多个表达式」，是另一种用法）。SQL 文本变化，但旧文本本身无法执行。
- **UNION 自引用 / 重复 / 跨管道合并改为报错**：`a.union(a)`、同一片段重复入队、把已属于另一条管道的片段合并进来，此前会导致渲染死循环或交叉引用，现直接抛异常。
- **`FuncExpr.getParameters()` 返回只读视图**：此前返回内部可变 `List`，调用方可借此改动表达式状态；现在修改会抛 `UnsupportedOperationException`。
- **`InCondition` 构造时对集合做快照**：构建后调用方再增删原集合不再影响已生成的条件（此前会造成占位符数量与参数列表不一致）。
- **⚠️ `selectByIds` / `deleteByIds` 入参由 `List<ID>` 改为 `Collection<? extends ID>`**：`IObjectSupport` 的两个方法与 `AbstractSqlSupport` 的对应实现同步修改，调用方可直接传入 `List`、`Set` 或任意 `Collection` 实现，无需再手工转换。
  - **为什么用 `? extends ID` 而不是 `Collection<ID>`**：泛型是不变型，`Collection<ID>` 在主键声明为 `Serializable`（代码生成器无法推断具体类型时的常见结果）时**仍然无法接受 `Set<Long>`**（`Collection<Long>` 不是 `Collection<Serializable>`）。只有 `Collection<? extends ID>` 才能同时接受 `Set<Long>` 与 `Set<Serializable>`。若仅把 `List` 换成 `Collection` 而不加通配符，等于付出了破坏兼容的代价却没解决实际问题。
  - **迁移影响**：
    - 直接调用方（`dao.selectByIds(list)` 等）：**源码兼容**，`List<ID>` 实参可自动匹配 `Collection<? extends ID>`，无需改动。
    - 已编译的调用方：**二进制不兼容**，方法描述符变化会导致升级后 `NoSuchMethodError`，需重新编译。
    - 直接实现 `IObjectSupport` 的第三方类：**源码不兼容**，必须把 `List<ID>` 改为 `Collection<? extends ID>`，否则编译失败。项目内唯一实现是 `AbstractSqlSupport`，已同步修改。
    - 覆写了 `selectByIds(List<ID>)` / `deleteByIds(List<ID>)` 的自定义 DAO：原 `@Override` 失效，会退化为重载而非覆写，**可能静默调用父类实现**，升级时必须检查。
  - **行为变化**：`Set` 等无序集合的迭代顺序与插入顺序不同，生成的 SQL 参数顺序会随之变化（`IN` 语义不依赖顺序，结果集不变）。若日志比对或语句缓存依赖 SQL 文本，需注意差异。
  - 可变参数重载 `selectByIds(ID...)` / `deleteByIds(ID...)` 保持不变，行为与签名均未调整。
- **⚠️ 移除 `IdUtils`（`2.0.3` 立即移除）**：`org.tinycloud.jdbc.id.IdUtils` 整体删除，**未经过弃用过渡期**。移除原因有两条：一是它与 `TinyJdbcRuntime` 各自持有一份 `SnowflakeId` 实例，而节点标识（workerId / datacenterId）由「MAC + 进程号」推导，同进程内两份实例必然得到相同节点标识，**会生成重复 ID**；二是它的 `objectId()` / `simpleUUID()` / `randomUUID()` 只是 JDK 与 `ObjectId` 的一行封装，无独立价值。替代写法见下方「替代方案」。
  - **替代方案**：
    - `IdUtils.nextId()` / `nextLongId()` / `getInstance()` → 注入 `TinyJdbcRuntime`，调用 `getSnowflakeId().nextId()`（与框架内部共用同一实例，也顺带消除了重复 ID 风险）。
    - `IdUtils.objectId()` → `ObjectId.nextId()`（`public static`，返回 24 位 `String`）。
    - `IdUtils.simpleUUID()` → `UUID.randomUUID().toString().replace("-", "")`（32 位）。
    - `IdUtils.randomUUID()` → `UUID.randomUUID().toString()`（36 位）。
  - **非 Spring 场景**：`TinyJdbcRuntime` 构造器需要 7～9 个参数，不宜由工具类调用方自行创建。若确实需要在无 Spring 环境下获取雪花 ID，请自行持有 `new SnowflakeId(workerId, datacenterId)` 并显式指定节点标识，不要依赖自动推导，否则与其他实例存在撞号风险。
  - README 已新增「手工获取各类 ID」章节（第 9 章），给出全部替代示例。

### 安全加固

- **闸门①：操作符白名单（新增 `util/SqlOperatorUtils`）**：所有操作符最终都汇入 `SimpleCondition` / `SubQueryCondition` 两个构造器，白名单在这两处统一强制，因此 `Join.on|and`（4 个方法）、`ConditionGroup.and|andIfAbsent`（6 个方法）、`SQL.on` 一次性全覆盖。`Join` 的 ON 条件已重构为直接复用 `SimpleCondition`，与 WHERE 条件共享同一套操作符与空值语义。
- **闸门②：标识符校验**：`SQL.table(table, alias)` 补上 `checkAlias`（此前只校验表名）；`FuncExpr.as(alias)` 由「仅判空」改为 `checkAlias`；`SubQueryCondition` 补齐子查询非空、操作符白名单，以及「`EXISTS`/`NOT EXISTS` 不得带列、`IN` 必须带列」的组合校验。
- **闸门③：原始片段信任模型**：`FuncExpr` 内部拆分为两条路径——`raw(String)` 按列引用校验（覆盖全部调用方字符串），新增包内可见的 `fragment(String)` 承载框架自建片段（`NOW()`、`DISTINCT col`、`INTERVAL n DAY`、整型字面量等），审计未点名的约 40 个 `FuncBuilder` 参数位由此一并收口。函数名经新增的 `SqlIdentifierUtils.checkFunctionName` 校验，拒绝 `"COUNT) OR (1=1"` 之类输入。
- **受信出口显式化**：新增 `FuncBuilder.raw(RawSql)` 与 `FuncExpr.of(RawSql)`；`RawSql` 版本的操作符重载使「确需白名单外运算符」有明确、可搜索的表达方式，而不是放宽白名单。

### 稳定性修复

- **空条件组不再渲染成 `()`**：`and` / `or` / `group` 传入空 `Consumer` 时跳过该嵌套块（不再产生非法 `()` 或悬空连接符），`GroupElement.toSql()` 与 `ConditionGroup.toSql()` 同时做防御性跳过。
- **UNION 管道完整性**：拒绝自引用、重复入队与跨管道合并。
- **`InCondition` 集合快照**：修复构建后外部改动集合导致占位符与参数不一致。
- **`GROUP_CONCAT` 分隔符按值转义**：分隔符被单引号包裹并双写转义 `'` / `\`，注入尝试无法逃逸字面量。
- **`IdGeneratorInterface` 默认方法空上下文 NPE（2.0.2 引入的回归）**：`IdGeneratorInterface` 新增 `nextId(IdContext)` 默认方法后，调用方写 `nextId(null)` 时 `IdContext` 比 `Object` 更具体，重载解析会选中该默认方法并触发 `context.getObj()` 的 NPE。该缺陷曾导致 `IdUtils` 的 `nextId()` / `nextLongId()` / `simpleUUID()` / `objectId()` 全部失效。修复内容：默认方法对 `null` context 降级为空实体，`SequenceGenerator.nextId(IdContext)` 补上 `null` 上下文校验（缺失时抛 `TinyJdbcException` 而非 NPE）。`IdUtils` 本身已在本次版本移除，不再涉及。
  - **版本订正**：该缺陷由 `9b794ce` 引入，`9b794ce` 已包含在 `v2.0.2` 标签内，因此**实际受影响版本为 2.0.2**，而非此前记录的「2.0.3 待发布」。2.0.3 为修复版本。

### 升级检查清单

- [ ] 全局搜索 `.and(`、`.on(`、`Join` 相关调用，确认自定义操作符都在白名单内；否则改用 `RawSql.wrap(...)` 重载。
- [ ] 全局搜索 `FuncBuilder.col(` / `count(` / `sum(` 等，确认字符串参数是列引用；自由表达式改用 `FuncBuilder.raw(RawSql.wrap(...))`。
- [ ] 全局搜索 `caseWhen(` / `_if(`，字符串条件改用 `RawSql.wrap(...)` 或 `FuncFactory`/`FuncExpr` 表达式。
- [ ] 全局搜索 `FuncExpr.of(`，改列为 `FuncExpr.of(RawSql.wrap(...))`（自由表达式）或 `FuncBuilder.col(...)`（列引用）。
- [ ] 复核依赖 `eq(col, null)` 生成 `= ?` 或依赖其参数个数的代码（如手工拼装参数数组、参数下标断言）。
- [ ] 复核无 ON 的 `leftJoin` / `rightJoin` / `innerJoin` 调用，改用 `crossJoin` 或补上 ON。
- [ ] 若断言了 `GROUP_CONCAT(... SEPARATOR x)` 的 SQL 文本，需按新的字面量形式更新。
- [ ] **全局搜索 `selectByIds(` / `deleteByIds(`**，确认是否有自定义 DAO 覆写了 `List<ID>` 版本；若存在需改为 `Collection<? extends ID>`，否则覆写会失效。
- [ ] **全局搜索 `IdUtils`**，按「移除 `IdUtils`」章节的替代方案逐个替换：雪花 ID 改为注入 `TinyJdbcRuntime`，`objectId()` 改为 `ObjectId.nextId()`，`simpleUUID()` / `randomUUID()` 改为 JDK `UUID`。

### 兼容性说明

| 用户侧能力 | 兼容性 |
|------------|--------|
| 基于 `BaseDao` 的常规 CRUD 调用 | ✅ 完全兼容 |
| `criteria` 条件构造器 | ✅ 完全兼容 |
| 分页 / 主键生成 / 代码生成器 | ✅ 完全兼容 |
| `SQL` 构造器：表名、列名、别名、排序、分组、插入、更新 | ✅ 兼容（校验更严，合法标识符不受影响） |
| `FuncBuilder` 传列名的既有用法 | ✅ 兼容 |
| 自定义操作符（白名单内） | ✅ 兼容 |
| 自定义操作符（白名单外） | ⚠️ 需改用 `RawSql` 重载 |
| `FuncBuilder` 传自由表达式的用法 | ⚠️ 需改用 `FuncBuilder.raw(RawSql.wrap(...))` |
| `caseWhen` / `_if` 传裸字符串条件 | ⚠️ 需改用 `RawSql.wrap(...)` |
| `FuncExpr.of(String)` 传自由表达式 | ⚠️ 需改用 `FuncExpr.of(RawSql)`；方法已弃用 |
| `eq(col, null)` 依赖 `= ?` 语义或参数个数 | ⚠️ 行为变更，现为 `IS NULL` 且无参数 |
| 无 ON 的非 CROSS JOIN | ❌ 不再允许，改用 `crossJoin` |
| `groupConcat` 分隔符的 SQL 文本 | ⚠️ 文本变化（`GROUP_CONCAT(name SEPARATOR ',')`），旧文本无法执行 |
| 直接调用 `IdUtils.*` | ❌ 类已移除，见「移除 `IdUtils`」章节的替代方案 |
| 调用 `selectByIds` / `deleteByIds`（传 List） | ✅ 源码兼容；⚠️ 需重新编译（二进制不兼容） |
| 调用 `selectByIds` / `deleteByIds`（传 Set 等集合） | ✅ 新增能力 |
| 直接实现 `IObjectSupport` 的第三方类 | ❌ 需把 `List<ID>` 改为 `Collection<? extends ID>` |
| 覆写 `selectByIds(List<ID>)` 的自定义 DAO | ⚠️ `@Override` 失效，可能静默调用父类实现 |
| `IdGeneratorInterface` 自定义实现（仅实现 `nextId(Object)`） | ✅ 兼容，默认方法会正确降级 |

---

## 2.0.2

> 发布日期：2026-09-08 ｜ 发布提交：`ab518531` ｜ 升级路径：2.0.1 → 2.0.2

### 类型概览

| 维度 | 内容 |
|------|------|
| 新增特性 | 内置主键生成器 `NanoId` / `ULID`；按 `@Column` 的结果映射器 `TableRowMapper`；批量插入模式 `BatchMode` |
| 架构重构 | 主键生成策略模型化（`IdGeneratorInterface` + `IdGeneratorRouter`）；生成器类下沉到 `id.generator` 子包；`SqlGenerator` 重命名为 `SqlAssembler`，方法统一 `build*` 前缀 |
| 稳定性修复 | 雪花 ID 回退与解析稳健化、DB2 分页写法、SQL 参数渲染与主键校验等多处修复 |
| 结果类型映射 | `TableRowMapper` 改按目标属性类型精确取值，修复 `BLOB/CLOB`、Oracle 特殊类型、`primitive` 空值、枚举及 `java.time` 转换；新增「列 → 字段」映射 |
| 代码生成器 | 按列精度精确映射 Java 类型；`IdType` 默认按主键自增自动推断；实体类注释模板修复 |
| 破坏性变更 | `SqlGenerator` 重命名为 `SqlAssembler`（直接调用方需修正用名）；`nanoId` / `ulid` / `uuid` 主键字段类型要求 `String` |
| 条件构造器 | `criteria` 补齐 `GROUP BY` / `HAVING`、聚合列表达式 `selectExpr`、`EXISTS` 子查询、`apply` 原始片段、同名 `in`/`notIn` 可变参数、`setField` 字段赋值 |

### 新增特性

- **NanoId 主键生成器（`bdeadef`）**：新增 `IdType.NANO_ID` 内置主键生成策略，生成面向 URL 的紧凑随机字符串。
- **ULID 主键生成器（`0559d53`）**：新增 `IdType.ULID` 内置主键生成策略，生成有序、可排序的 26 位 ULID 字符串。
- **按 `@Column` 的结果映射器（`362bf3f`）**：新增 `TableRowMapper`，识别 `@Column.value()` 做「列名 → 属性名」精确映射，修复自定义 `@Column` 查询结果映射为 `null` 的问题；`AbstractSqlSupport` 的 `select` / 分页查询默认改用该映射器（赋值仍复用 Spring `BeanWrapper`，类型转换能力与 `BeanPropertyRowMapper` 一致）。
- **`TableRowMapper` 按目标类型精确取值（`b3feadd`）**：结果映射改按目标属性类型经 Spring `JdbcUtils.getResultSetValue` 精确取值，替代原先的 `rs.getObject` 裸取值，修复 `BLOB/CLOB`、Oracle 特殊类型、`primitive` 空值、枚举及 `java.time` 等场景的转换失败问题；`TableRowMapper` 注入 `DefaultConversionService`，类型处理能力与 `BeanPropertyRowMapper` 对齐。随同新增 `TableParserUtils.resolveColumnToFieldMap` / `TableInfo.getColumnToFieldMap`，暴露「列名 → 字段」映射。
- **`FuncBuilder` 补齐 Lambda 重载（`d81c19a`）**：`FuncBuilder` 支持 `TypeFunction`（方法引用）形式的函数参数，用法更贴近流畅 API。

### 安全性加固

- **标识符安全边界（`2.0.2`）**：新增 `SqlIdentifierUtils` 白名单校验器，对 SQL 构建器 / 条件构造器中的表名、列引用、别名、裸列名做默认严格校验，拒绝含空白、分号、引号、注释、括号、前导数字等非法标识符，阻断标识符拼接注入。`last(String)` 也默认做尾部片段安全校验（拒绝分号 / 引号 / 注释符）；新增受信任原始 SQL 标记 `RawSql`（`SQL.raw(...)` / `last(RawSql)`）作为显式授权出口，仅应传入可信常量。Lambda 列（`TypeFunction`，经实体元数据解析）与 `FuncBuilder` 表达式参数保持透明、不做校验。

- **原始 SQL 片段加固（`2.0.2`）**：新增 `SqlIdentifierUtils.checkTailClause()`，在字符级校验之上拒绝 `SELECT` / `UNION` / `INSERT` 等语句级关键字与顶层 `OR` / `AND`，`last(String)` 与 `apply(String)` 已接入，避免 `last("LIMIT 1 UNION SELECT ...")`、`apply("1=1 OR 1=1")` 改变查询语义；`UPDATE` 刻意放行以兼容 `FOR UPDATE`。含子查询的 `exists` / `having` / `selectExpr` 保持原字符级校验，不受限的原始 SQL 仍请使用 `RawSql` 显式授权。

### 批量写入优化

- **批量插入模式（`2.0.2`）**：新增 `BatchMode`（`JDBC_BATCH` / `MULTI_VALUE`）。`JDBC_BATCH` 为默认值，沿用 `JdbcTemplate.batchUpdate`；`MULTI_VALUE` 把集合切块后生成单条多值 `INSERT ... VALUES (...),(...)`，显著减少网络往返与解析开销。可通过 `tiny-jdbc.batch-insert-mode` / `tiny-jdbc.batch-insert-size` 配置，或调用 `batchInsert(collection, ignoreNulls, mode)` 显式指定。
- **`rewriteBatchedStatements` 定位**：该参数属于 MySQL JDBC URL 配置，框架无法代码内强制。`JDBC_BATCH` 模式下建议连接串携带 `rewriteBatchedStatements=true` 才真正合并往返；`MULTI_VALUE` 模式不依赖该参数，天然减少往返。
- **主键回写限制（`2.0.2`）**：批量写入下自增主键<b>不回写</b>到实体（多行 INSERT 的生成键无法可靠按行映射）；单条 `insert(entity)` 仍回写。非自增主键（如 `ASSIGN_ID` / `NANO_ID`）在批量前逐实体的 `IdGeneratorRouter` 生成并回写，再打包参数。
- **列一致性约束**：`MULTI_VALUE` 要求集合内所有实体的可写列集一致。`ignoreNulls=true` 时以首个实体的非空列集为准，后续实体列集不一致将抛出明确异常；`ignoreNulls=false` 时 null 字段以 SQL `NULL` 占位保留。
- **多值模式返回值语义（`2.0.2`）**：`MULTI_VALUE` 下 `batchInsert` 返回的是<b>语句级</b>影响行数，同一多值 `INSERT` 内各元素数值相同，不可对数组求和，也不能据此判断单行是否插入成功；需要真实逐行影响行数请使用 `JDBC_BATCH` 模式。

### 底层 API 调整（重命名）

- **`SqlGenerator` 重命名为 `SqlAssembler`（`2.0.2`）**：SQL 组装器类名更贴合「把实体 / 条件构造器 / 主键列表翻译成可执行 SQL」的职责；所有构建方法统一为 `build*` 前缀（如 `insertSql` → `buildInsertSql`、`selectByIdsSql` → `buildSelectByIdsSql`），与已有 `buildBatchInsert` 命名保持一致。直接调用旧 `SqlGenerator.*` 或按旧名 import 的项目需同步修改。
- **类注释重写（`2.0.2`）**：`SqlAssembler` 类级注释按「职责边界 / 输入分类 / 元数据规则 / 批量插入」四块重写，准确描述其实际作用（只组装不执行、收敛 `@Table` / `@Column` / `@Id` 规则）。


### 主键生成架构重构

- **主键生成策略模型化（`fbe96e0`）**：主键生成逻辑从 `SqlGenerator` 内联分支抽离为 `IdGeneratorInterface` + `IdGeneratorRouter`，按 `IdType` 统一分发生成器并完成类型校验、类型转换与实体字段回写。
- **生成器类下沉（`9b62283`）**：`ObjectIdGenerator` / `SequenceGenerator` / `SnowflakeIdGenerator` / `UuidGenerator` 等实现类移至 `id.generator` 子包。
- **雪花 ID 稳健化（`ac2ce74` / `e3aec67`）**：雪花 ID 回退改为随机化，修复时间戳反解与中断标志；`getWorkerId` 解析更稳健并修正注释。

### 稳定性修复

- **DB2 分页写法（`f056c01` / `163ff7c`）**：DB2 分页改用 `ROWNUMBER() OVER()` 写法，与主流分页插件保持一致；修正 DB2 分页函数名，并对未知数据库类型显式报错。
- **日志 SQL 参数渲染（`9b794ce`）**：修正日志中 SQL 参数渲染，忽略字符串与注释内的占位符，避免误替换。
- **主键与字段校验（`775edc8` / `ca3aa8b`）**：`insertSql` 增加多 `@Id` 校验；`selectSql` 全字段 `exist=false` 时给出明确错误。
- **自动填充列名解析（`250aac8`）**：修正 `strictUpdateFill` 注释，并支持按 `@Column` 解析更新列名。
- **COUNT 查询条件提取（`2.0.2`）**：`selectCount` 不再复用 `whereSql()` 的排序与 `last()` 尾片段，改为仅取条件部分（`whereConditions()`）；避免生成 `SELECT COUNT(*) ... ORDER BY ...` 或 `FOR UPDATE` 等，在 PostgreSQL 等数据库上非法 / 语义错误的聚合查询。

- **criteria 健壮性（`2.0.2`）**：`in` / `notIn` 可变参数收到 `(Object[]) null` 时不再抛 NPE，改为 `whether=true` 抛明确 `TinyJdbcException`、`whether=false` 直接跳过且不求值；嵌套 `and/or` 若使用 `selectExpr` / `groupBy` / `having` / `orderBy` / `last` 立即抛出 `TinyJdbcException`，避免 HAVING 参数进入参数列表却不被渲染造成的占位符与参数错位。

### 工具类健壮性

- **`SqlIdentifierUtils.checkTailSql` 括号配对**：新增括号深度统计校验，`(` / `)` 不配对直接抛 `TinyJdbcException`，堵住 `exists("subq) OR (1=1")` 可用不配对括号 + `OR` 绕过的注入路径。`last` / `apply` 保持关键字级加固 + 括号配对双重防护；`exists` / `selectExpr` / `having` 受括号配对保护，不含关键字级拦截。`RawSql` 不受限授权机制不变。
- **`getPrimitiveDefaultValue` 类型修正**：`int/long/float/double` 统一返回 `Integer 0` 的缺陷已修复，现分别返回 `0`、`0L`、`0F`、`0D`。
- **`ignoreConvertError` 异常拦截补齐**：`parse*`、`BigDecimal`、`BigInteger` 与 Boolean 解析分支统一改为 try-catch，异常时按 `ignoreConvertError` 返回 `null`，与"忽略转换错误"声明一致。
- **`TableNameParser` 空输入保护**：null SQL 抛 `TinyJdbcException`；空 tokens 在 `accept()` 中直接返回；`processFromToken` 增加 index 越界检查。
- **`TableParserUtils.clearCache()`**：新增公共 `clearCache()` 清理入口，与 `ReflectUtils` 对齐；两者均无自动淘汰（无 `ClassValue`/弱键），热部署时需手动调用。
- **`Locale.ROOT` 替换**：`TableInfo.getFieldByColumn`、`TableRowMapper.mapRow`、`TableParserUtils.buildColumnToField`、`TableNameParser` 内三处 `toLowerCase()` 改为 `toLowerCase(Locale.ROOT)`，修复土耳其等 locale 下 `I/İ` 映射错位。
- **重复列名检测**：`TableParserUtils` 构建列映射时检测 `columnToField` 已存在同列名映射，抛 `TinyJdbcException("Duplicate column '...'")`，替代原先的静默覆盖。
- **`ArrayUtils.mergeMultipleArrays` 引用跳过修复**：改为按索引跳过首次出现，同一实例重复出现时正常复制。
### 条件构造器增强（criteria）

- **`groupBy` / `having`（`2.0.2`）**：`QueryCriteria` / `LambdaQueryCriteria` 支持 `GROUP BY` 与 `HAVING`，拼接顺序为 `WHERE ... GROUP BY ... HAVING ... ORDER BY`；`having(String, Object...)` 参数化绑定，默认做尾部片段安全校验。
- **`selectExpr`（`2.0.2`）**：支持把受信任的聚合 / 函数表达式作为查询列（如 `count(*) as cnt`、`sum(amount)`、`date(create_time)`），配合 `groupBy` 实现聚合统计；走 `SqlIdentifierUtils.checkTailSql` 安全校验。
- **`exists` / `notExists`（`2.0.2`）**：支持 `EXISTS` / `NOT EXISTS` 子查询条件（如 `exists("select 1 from t_order o where o.user_id = t.id")`），子查询以小括号包裹，可带 `?` 参数。
- **`apply`（`2.0.2`）**：支持追加受信任的原始 SQL 条件片段（如 `apply("date(create_time) = ?", v)`、`apply("a = b")`），兜底字段间比较 / 函数条件。
- **`in` / `notIn` 可变参数（`2.0.2`）**：新增 `Object...` 可变参数重载，与既有 `Collection` 版同名共存（对齐 MyBatis-Plus）；注意传裸 `null` 会因重载歧义编译失败，空值请传 `Collections.emptyList()`（空集合仍走“运行时应抛 `TinyJdbcException`”校验）。
- **`setField`（`2.0.2`）**：`UpdateCriteria` / `LambdaUpdateCriteria` 支持字段对字段赋值（`setField("create_time", "update_time")` → `create_time = update_time`），取值以列引用写入 SQL、不入参数列表。

### 代码生成器增强

- **Java 类型映射精确化（`a50cc43`）**：`TypeUtils.getJavaType` 新增按列大小与小数位精确分派 —— `TINYINT`→`Byte`、`SMALLINT`→`Short`、`DECIMAL`/`NUMERIC` 按 `decimalDigits` 与 `columnSize` 映射为 `BigDecimal` / `Integer` / `Long`、`DATE`/`TIME`/`TIMESTAMP`/`TIMESTAMP_WITH_TIMEZONE` 分别映射为 `LocalDate` / `LocalTime` / `LocalDateTime` / `OffsetDateTime`；主键与普通列均传入列大小参与判定。
- **主键策略自动推断（`a50cc43`）**：`StrategyConfig` 的 `idType` 默认由 `INPUT` 改为 `null`，代码生成器根据主键列是否自增自动推断（自增 → `AUTO_INCREMENT`，否则 → `INPUT`），显式设置则固定使用该策略；相关注释一并补充。
- **实体类注释模板修复（`e51249e`）**：修复 `entity.ftl` 中 `@author` / `@date` 被 `tableComment?has_content` 包裹、表无注释时这两行随之消失的问题；现调整为 `@author` / `@date` 始终输出，表注释作为可选部分。
- **代码生成器单元测试（`5a3f92a` / `e51249e`）**：新增基于内存 `TableMeta` 的生成测试与实体注释模板回归用例 —— 覆盖默认 / 显式 / 自动推断 `IdType`，并分别校验表有无注释时 `@author` / `@date` 均正确输出。

### 依赖维护

- **Maven 插件版本更新（`28500d3`）**：更新构建插件版本，保持构建稳定性。

### 升级检查清单

- [ ] 如使用 `@Id(idType = IdType.NANO_ID)` / `IdType.ULID`，确认主键字段类型为 `String`（`NANO_ID` / `ULID` / `UUID` 均要求 `String`）。
- [ ] 如直接引用 `IdUtils` 或具体生成器实现（`ObjectIdGenerator` / `SequenceGenerator` 等）为公开 API，请核对包路径迁移至 `id.generator`。
- [ ] 回归验证自定义 `@Column` 实体类的查询与分页结果映射，确认映射行为符合预期。
- [ ] 如使用代码生成器：核对新生成的 `java.time` / `Byte` / `Short` 类型与主键策略（自增 → `AUTO_INCREMENT`，非自增 → `INPUT`）是否符合预期；类型映射有变化，旧项目可能需调整实体字段类型。
- [ ] 如用 criteria 的 `groupBy` / `having` 聚合，确认用 `selectExpr` 选中了聚合列（如 `count(*) as cnt`）；仅 `GROUP BY` 而 `SELECT` 含非分组列，在 `ONLY_FULL_GROUP_BY` / PostgreSQL 等数据库会报错。

---

## 2.0.1

> 发布日期：2026-08-27 ｜ 发布提交：`720b68f` ｜ 升级路径：2.0.0 → 2.0.1

### 类型概览

| 维度 | 内容 |
|------|------|
| 重大重构 | SQL 构造器重构，支持像写 SQL 一样组合复杂语句 |
| 破坏性变更 | `Expression` 移除，函数能力并入 `FuncBuilder` / `FuncExpr` |
| 稳定性优化 | 泛型解析支持 CGLIB 代理、反射工具精简 |
| 测试 | SQL 构造器测试集中维护，95 项全绿 |

### ⚠️ 破坏性变更（升级必读）

- **`Expression` 类移除（`d2f7f03`）**：旧 SQL 函数表达式类已删除，`count` / `sum` / `avg` / `max` / `min` / `coalesce` / `ifNull` / `caseWhen` 等能力合并到 `FuncBuilder` / `FuncExpr`。直接使用 `Expression.of(String)` 的代码需迁移为 `FuncExpr.of(String)`。

### SQL 构造器重构

- **组合式复杂语句（`d2f7f03`）**：`SQL` 构造器全面升级，支持像写 SQL 一样组合复杂语句；新增主表别名、多行插入、函数嵌套、`caseWhen` 三参数等能力，并补齐 Lambda 重载（`insert` / `join` / `onDuplicateKeyUpdate` / 自定义操作符）。
- **JOIN 增强（`d2f7f03`）**：`JOIN` 表名支持直接传入实体类；`ConditionGroup` 新增 `xxxIfAbsent` 判空跳过与块级开关。
- **UNION 修复（`d2f7f03`）**：修复 UNION 的 `ORDER BY` / `LIMIT` / 行锁应用到整体的问题。
- **文档重写（`d2f7f03`）**：重写 `SQL.md` 并补充用法速查。

### 泛型与反射优化

- **泛型类型解析支持 CGLIB 代理（`b3656a8`）**：移除过时的 `ParameterizedType` 反射方式，集成 Spring `GenericTypeResolver`；`@Transactional` / `@Async` 等切面代理场景下不再出现 `ClassCastException`。
- **反射工具精简（`eb37e99`）**：移除自定义 `ClassUtils`，改用 Spring 框架实现；`ReflectUtils.getFields` 增加防御性拷贝选项，避免缓存污染。

### 测试整理

- **SQL 构造器测试用例合并（`480ecff`）**：分散的验证类合并为 `SQLBuilderVerifyMain`，按能力模块分区维护，全量 95 项测试通过。

### 升级检查清单

- [ ] 全局搜索 `Expression`，迁移至 `FuncBuilder` / `FuncExpr`。
- [ ] 在 `@Transactional` / `@Async` 等切面代理场景回归验证泛型 DAO 的类型解析。
- [ ] 回归验证 `SQL` 构造器的既有用法（JOIN、UNION、子查询等）。

### 兼容性说明

| 用户侧能力 | 兼容性 |
|------------|--------|
| 基于 `BaseDao` 的常规 CRUD 调用 | ✅ 完全兼容 |
| `SQL` 构造器既有用法 | ✅ 兼容，并新增多项能力 |
| 泛型 DAO（含切面代理场景） | ✅ 修复 `ClassCastException` |
| `Expression.of(String)` | ❌ 已移除，改用 `FuncExpr.of(String)` |

---

## 2.0.0

> 发布日期：2026-08-11 ｜ 发布提交：待发布 ｜ 升级路径：1.9.9 → 2.0.0

### 类型概览

| 维度 | 内容 |
|------|------|
| 架构升级 | `GlobalConfig` 移除；Starter 绑定属性，core 持有不可变运行时上下文 |
| 破坏性变更 | 静态配置 API 删除、`close-conn` 删除、部分底层扩展 API 参数调整 |
| 事务一致性 | 数据库类型识别改用 Spring 事务连接管理 |

### ⚠️ 破坏性变更（升级必读）

- **移除 `GlobalConfig`**：不再提供 `GlobalConfig.setConfig()` / `GlobalConfig.getConfig()` 等静态 API。框架内部统一通过 `TinyJdbcRuntime` 获取运行时配置、ID 生成器和自动填充处理器，避免多 Spring 上下文、集成测试之间共享可变状态。
- **`TinyJdbcProperties` 保持在 Starter 模块**：继续使用 `org.tinycloud.jdbc.TinyJdbcProperties` 进行 Spring Boot 配置绑定；core 仅保留不依赖 Spring Boot 的 `TinyJdbcRuntime`，用户无需修改属性类 import。
- **移除 `tiny-jdbc.close-conn`**：数据库类型识别使用 `DataSourceUtils.getConnection()` / `releaseConnection()` 管理连接；不再允许通过配置关闭或绕过连接释放，以保证事务绑定连接不会被框架提前关闭。
- **底层扩展 API 调整**：直接调用 `SqlAssembler.buildInsertSql(...)`、直接创建 `JdbcTemplateHelper`，或自定义继承 `AbstractSqlSupport` 的项目，需传入 / 提供 `TinyJdbcRuntime`。

### 连接释放与连接池兼容性

- **统一使用 Spring 事务感知连接管理**：数据库类型识别从直接 `DataSource#getConnection()` 改为 `DataSourceUtils.getConnection()` / `releaseConnection()`。
- **事务场景不会提前关闭连接**：当前线程已绑定事务连接时，`releaseConnection()` 不会在识别数据库类型后将其归还，仍由 Spring 在事务完成时统一处理。
- **非事务场景会归还连接池**：对于 Druid、HikariCP、DBCP 等连接池，释放逻辑会关闭逻辑连接并归还池中，通常不会直接断开数据库物理连接。
- **为什么移除 `close-conn`**：设为 `false` 会使非事务连接长期处于借出状态并可能耗尽连接池；设为 `true` 后由框架直接关闭又无法正确区分事务绑定连接。2.0.0 固定采用 Spring 的事务感知释放策略。

| 场景 | 2.0.0 行为 |
|------|------------|
| `@Transactional` 方法内 | 保留线程绑定连接，事务结束时由 Spring 释放 |
| 非事务方法内 | 释放逻辑连接并归还连接池 |
| Druid 等连接池 | 归还连接池，不等同于立即关闭数据库物理连接 |

### 升级检查清单

- [ ] 全局搜索 `GlobalConfig`，删除静态配置初始化和访问代码。
- [ ] 如直接使用 `TinyJdbcProperties`，确认仍从 `org.tinycloud.jdbc.TinyJdbcProperties` 导入。
- [ ] 删除 `tiny-jdbc.close-conn` 配置项；不要以关闭开关替代 Spring 的 `DataSourceUtils` 连接释放。
- [ ] 如直接使用 `SqlAssembler.buildInsertSql(...)`，补充 `TinyJdbcRuntime` 参数。
- [ ] 如自定义继承 `AbstractSqlSupport`，实现 `getTinyJdbcRuntime()`。
- [ ] 如直接 `new JdbcTemplateHelper(...)`，在构造参数中传入 `TinyJdbcRuntime`。
- [ ] 在事务方法及多数据源场景回归验证分页与数据库类型自动识别。

### 兼容性说明

| 用户侧能力 | 兼容性 |
|------------|--------|
| `tiny-jdbc.*` 配置（不含 `close-conn`） | ✅ 完全兼容 |
| 继承 `BaseDao` 的常规 CRUD 调用 | ✅ 完全兼容，无需新增构造器 |
| `GlobalConfig` 静态 API | ❌ 已移除 |
| `org.tinycloud.jdbc.TinyJdbcProperties` | ✅ 包路径保持不变 |
| 自定义 `AbstractSqlSupport` | ⚠️ 需实现运行时上下文方法 |

---
## 1.9.9

> 发布日期：2026-08-05 ｜ 发布提交：`ac2753c` ｜ 升级路径：1.9.8 → 1.9.9

### 类型概览

| 维度 | 内容 |
|------|------|
| 新增特性 | 2 项（`Collection` 集合入参、SQL 统计结果日志） |
| 兼容性 | ✅ 现有 `List` 调用完全兼容 |
| 文档 | Maven 坐标和使用说明同步至 `1.9.9` |

### 关键变更

- **`IN` / `NOT IN` 参数放宽为 `Collection`（`1b56ee6`）**：调用方不再局限于 `List`，可直接传入 `Set` 等 `Collection` 实现；原有 `List` 写法无需调整。
- **SQL 拦截器执行链重构并支持结果统计日志（`47df74d`）**：SQL 统计能力可记录执行结果，便于排查数据访问行为。

### 升级检查清单

- [ ] 如项目自定义 SQL 拦截器，验证拦截顺序和日志输出是否符合预期。
- [ ] 如需使用集合去重语义，可将 `in` / `notIn` 参数由 `List` 替换为 `Set`；非必需。

### 兼容性说明

| 用户侧能力 | 兼容性 |
|------------|--------|
| `in` / `notIn` 传入 `List` | ✅ 完全兼容 |
| `in` / `notIn` 传入其他 `Collection` | ✅ 新增支持 |
| 自定义 SQL 拦截器 | ⚠️ 建议回归验证 |

---

## 1.9.8

> 发布日期：2026-06-08 ｜ 发布提交：`73c28e7` ｜ 升级路径：1.9.7 → 1.9.8

### 类型概览

| 维度 | 内容 |
|------|------|
| Bug 修复 | 4 项（代码生成、模板、`updateById`、多主键） |
| 稳定性优化 | 3 项（Class 缓存、集合空值保护、JDBC URL 解析） |
| 破坏性变更 | 无 |

### Bug 修复

- **代码生成器字段注释修复（`6dc4474`）**：字段注释改为读取列注释，避免所有字段误写为表注释。
- **代码生成模板修复（`0ff1b9d`）**：修正模板内容错误。
- **`updateById` 空更新字段保护（`2053759`）**：没有可更新字段时不再抛出底层字符串截取异常。
- **多 `@Id` 保护（`41be64d`）**：框架不支持复合主键时明确抛出异常，避免生成错误 SQL。

### 架构与健壮性优化

- **Class 缓存改用 `ClassValue`（`773faf6`）**：降低 Class 元数据缓存的生命周期管理风险。
- **`in` / `notIn` 空集合保护（`c4b6d47`）**：避免空集合或 `null` 进入 SQL 构建过程。
- **JDBC URL 解析重构（`6c8c935`）**：提升数据库类型识别的健壮性。

### 升级检查清单

- [ ] 实体类只能保留一个 `@Id`；复合主键场景需在业务侧自行处理。
- [ ] 执行代码生成后，检查生成字段注释是否符合数据库列注释。

---

## 1.9.7

> 发布日期：2026-05-09 ｜ 发布提交：`9399f8d` ｜ 升级路径：1.9.6 → 1.9.7

### 类型概览

| 维度 | 内容 |
|------|------|
| 新增模块 | 1 项（`tiny-jdbc-codegen`） |
| 新增能力 | 3 项（SQL 构造器升级、自动填充、批量填充） |
| 破坏性变更 | 1 项（移除部分歧义 `update` 重载） |

### 新增特性

- **新增代码生成器模块（`8cb228d`）**：提供实体、DAO 等代码生成基础能力。
- **代码生成器支持作者配置（`21e7a09`）**：生成文件可输出作者信息。
- **实体字段自动填充（`9b9b548` / `360c666`）**：引入 `MetaObjectHandler`，插入和批量插入可执行自动填充。
- **SQL 构造器升级（`e67423d`）**：完善构造器能力及配套使用文档。

### ⚠️ 破坏性变更（升级必读）

- **移除部分 `update` 重载（`f0733c6`）**：为减少“实体更新”和“条件更新”之间的歧义，删除了部分易误用的重载方法。

### 升级检查清单

- [ ] 全局搜索 `update(`，通过编译检查定位已删除重载，并迁移到保留的明确更新方法。
- [ ] 如启用自动填充，实现并配置 `MetaObjectHandler`，同时验证批量插入字段值。
- [ ] 如使用代码生成器，新增 `tiny-jdbc-codegen` 依赖并核对模板生成结果。

---

## 1.9.6

> 发布日期：2025-12-14 ｜ 发布提交：`e8d5672` ｜ 升级路径：1.9.5 → 1.9.6

### 类型概览

| 维度 | 内容 |
|------|------|
| Bug 修复 | 1 项（配置错误） |
| 破坏性变更 | 无 |

### 关键变更

- **配置修复（`e8d5672`）**：修正 `1.9.5` 发布后的配置错误。

---

## 1.9.5

> 发布日期：2025-12-14 ｜ 发布提交：`253e457` ｜ 升级路径：1.9.4 → 1.9.5

### 类型概览

| 维度 | 内容 |
|------|------|
| 新增特性 | 2 项（拦截器机制、统计拦截器） |
| 默认行为 | 统计拦截器默认关闭 |
| 破坏性变更 | 无 |

### 关键变更

- **拦截器机制（`4e9e036`）**：为 SQL 执行流程提供扩展入口。
- **统计拦截器（`a7e999c`）**：新增 SQL 统计能力，默认不启用，避免影响现有运行行为。

---

## 1.9.4

> 发布日期：2025-12-04 ｜ 发布提交：`295a691` ｜ 升级路径：1.9.3 → 1.9.4

### 类型概览

| 维度 | 内容 |
|------|------|
| 新增特性 | 2 项（`@Column.exist`、`batchInsert` 重载） |
| 稳定性优化 | 3 项（自动配置、Snowflake、构造器） |
| 破坏性变更 | 无 |

### 关键变更

- **`@Column.exist`（`fb1ba8e`）**：可标记实体字段不参与表字段映射。
- **批量插入重载（`ae57915`）**：扩展 `batchInsert` 调用方式，并补充使用说明。
- **Snowflake 初始化降级（`99bed2c`）**：初始化失败时增加降级处理；同时优化容器环境中的 `workerId` 获取（`e564868`）。
- **自动配置与构造器优化（`0da3058` / `72ce880`）**：改善启动和构造器使用体验。

---

## 1.9.3

> 发布日期：2025-11-06 ｜ 发布提交：`9f52db0` ｜ 升级路径：1.9.2 → 1.9.3

### 关键变更

- **JDK 8 缓存优化（`1c731c7`）**：新增 `ConcurrentHashMapUtils`，规避 JDK 8 `ConcurrentHashMap.computeIfAbsent` 的性能问题。
- **依赖管理调整（`daa7fb3`）**：更新 POM 依赖组织方式。

---

## 1.9.2

> 发布日期：2025-11-02 ｜ 发布提交：`e95f73e` ｜ 升级路径：1.9.1 → 1.9.2

### 关键变更

- **Lambda 元数据与缓存优化（`3fa5247` / `1cde0dd`）**：改善极端场景下的 Lambda 属性解析，并优化缓存写入。

---

## 1.9.1

> 发布日期：2025-10-30 ｜ 发布提交：`3f59f96` ｜ 升级路径：1.9.0 → 1.9.1

### 关键变更

- **SQL 值转换优化（`34fd474`）**：`SqlGenerator` 使用 `ConvertUtils` 处理数据转换。
- **JDBC URL 解析优化（`9d379df`）**：提升 URL 获取逻辑的健壮性。
- **移除 `TinyJdbcVersion`（`4781cf7`）**：内部版本方案调整；如业务代码直接依赖该类，需先完成编译验证。

---

## 1.9.0

> 发布日期：2025-10-20 ｜ 发布提交：`60f1938` ｜ 升级路径：1.8.9 → 1.9.0

### 关键变更

- **分页插件支持多数据源（`f110ff0` / `b606136` / `f06c63b`）**：根据运行时数据源处理分页方言。
- **`Parser` 泛型化（`c5efdf0`）**：改善创建实例时的类型检查体验。

---

## 1.8.9

> 发布日期：2025-08-10 ｜ 发布提交：`767e04d` ｜ 升级路径：1.8.8 → 1.8.9

### 关键变更

- **华为云 GaussDB 适配（`b93b384`）**：新增数据库方言支持。
- **默认构造方法（`a44159d`）**：改善部分对象创建场景。

---

## 1.8.8

> 发布日期：2025-07-18 ｜ 发布提交：`4e90570` ｜ 升级路径：1.8.7 → 1.8.8

### 类型概览

| 维度 | 内容 |
|------|------|
| 安全性优化 | 1 项（分页参数改用占位符） |
| 破坏性变更 | 无 |

### 关键变更

- **分页参数化重构（`29b975a`）**：分页 SQL 由字符串拼接改为占位符传参，降低 SQL 注入风险。

---

## 1.8.7

> 发布日期：2025-07-14 ｜ 发布提交：`c8584b3` ｜ 升级路径：1.8.6 → 1.8.7

### 类型概览

| 维度 | 内容 |
|------|------|
| 新增特性 | 1 项（`selectSingleColumn`） |
| Bug 修复 | 1 项（批量插入 SQL 为空） |
| 破坏性变更 | 1 项（`selectForObject` 更名） |

### ⚠️ 破坏性变更（升级必读）

| 旧 API | 新 API |
|---------|--------|
| `selectForObject(String, Class, Object...)` | `selectOneObject(String, Class, Object...)` |
| `selectForObject(SQL, Class)` | `selectOneObject(SQL, Class)` |

### 关键变更

- **新增单列查询（`c5a2912`）**：`BaseDao` 增加 `selectSingleColumn`。
- **方法名称标准化（`c5a2912`）**：`selectForObject` 统一更名为 `selectOneObject`，强调仅返回单条结果。
- **批量插入修复（`4eee6e5`）**：修复 `batchInsert` 生成 SQL 为空的问题。

### 升级检查清单

- [ ] 全局搜索 `selectForObject` 并替换为 `selectOneObject`。
- [ ] 为单行单列查询优先使用 `selectSingleColumn`。

---

## 1.8.6

> 发布日期：2025-07-07 ｜ 发布提交：`a796240` ｜ 升级路径：1.8.5 → 1.8.6

### 关键变更

- **条件化 `set`（`dec9f03`）**：更新构造器的 `set` 方法支持 `whether`，可按条件决定是否生成更新字段。

---

## 1.8.5

> 发布日期：2025-06-30 ｜ 发布提交：`c46e6b2` ｜ 升级路径：1.8.4 → 1.8.5

### 关键变更

- **排序与方言扩展（`5a4c427` / `4b0df9f`）**：新增 `orderByDesc` 并补充数据库方言。
- **Snowflake 配置类型调整（`684465d`）**：`DatacenterAndWorkerProvider` 属性调整为 `Long`。

---

## 1.8.4

> 发布日期：2025-06-17 ｜ 发布提交：`b878bd3` ｜ 升级路径：1.8.3 → 1.8.4

### 关键变更

- **条件化排序（`f537e6f`）**：`orderBy` 重载支持 `whether`。
- **空页性能优化（`7dc7ae4`）**：总记录数为 `0` 时不再执行分页查询。

---

## 1.8.3

> 发布日期：2025-06-11 ｜ 发布提交：`3cfb687` ｜ 升级路径：1.8.2 → 1.8.3

### 关键变更

- **新增 `selectAll`（`fa34a24`）**：提供全量实体查询快捷方法。
- **条件参数修复（`8755471`）**：修复 `UpdateCriteria` 参数顺序错误。
- **SQL 构造器整理（`3a356d0`）**：优化内容与文档；相关集合参数调整为 `List`（`0f565f2`）。

---

## 1.8.2

> 发布日期：2025-05-30 ｜ 发布提交：`11cb7ec` ｜ 升级路径：1.8.1 → 1.8.2

### 类型概览

| 维度 | 内容 |
|------|------|
| 新增特性 | SQL 构造器、缓存清理、`NamedParameterJdbcTemplate` 包装 |
| Bug 修复 | 首个 `and()` / `or()` 条件异常 |
| 破坏性变更 | `GlobalConfigUtils` 删除、`SqlGenerator` / `SqlProvider` 包路径调整 |

### 新增特性

- **SQL 构造器初版（`b7de9ca` / `548a049` / `5347dc0`）**：支持 `notIn`、`notLike`、`notBetweenAnd`、`groupBy`、`having` 等能力。
- **JDBC 包装与缓存控制（`321def2` / `dcce6f0`）**：新增 `NamedParameterJdbcTemplate` 包装和 `clearCache`。
- **`BaseDao` 接入 SQL 构造器（`a01a9ea`）**：可从 DAO 使用 SQL 构造器能力。

### ⚠️ 破坏性变更（升级必读）

| 变更 | 升级动作 |
|------|----------|
| 删除 `GlobalConfigUtils`（`505a502`） | 将静态调用迁移至 `GlobalConfig` 对应方法 |
| `SqlGenerator` 包路径迁移（`6bd1768`） | `org.tinycloud.jdbc.sql.SqlGenerator` → `org.tinycloud.jdbc.support.SqlAssembler` |
| `SqlProvider` 包路径迁移（`6bd1768`） | `org.tinycloud.jdbc.sql.SqlProvider` → `org.tinycloud.jdbc.support.SqlProvider` |

### 升级检查清单

- [ ] 全局搜索 `GlobalConfigUtils`，替换为 `GlobalConfig`。
- [ ] 更新 `SqlGenerator`、`SqlProvider` 的 import。
- [ ] 对包含首个 `and()` / `or()` 的查询条件执行回归测试。

---

## 1.8.1

> 发布日期：2024-12-18 ｜ 发布提交：`0988a71` ｜ 升级路径：1.8.0 → 1.8.1

### 关键变更

- **SQL 尾部拼接（`cf45736`）**：构造器新增 `last`。
- **Snowflake 配置优化（`83205e8`）**：新增 `DatacenterAndWorkerProvider`。

---

## 1.8.0

> 发布日期：2024-10-17 ｜ 发布提交：`e5a3155` ｜ 升级路径：1.7.9 → 1.8.0

### 关键变更

- **条件构造器 `whether`（`98be02d`）**：布尔值控制条件是否加入最终 SQL。

---

## 1.7.9

> 发布日期：2024-10-14 ｜ 发布提交：`6d6e3f7` ｜ 升级路径：1.7.8 → 1.7.9

### 关键变更

- **业务扩展工具（`7b2bc7b`）**：新增 `JdbcTemplateHelper`。
- **ID 泛型约束（`93f8cc2`）**：ID 类型必须实现 `Serializable`。

---

## 1.7.8

> 发布日期：2024-08-23 ｜ 发布提交：`b15fa34` ｜ 升级路径：1.7.7 → 1.7.8

### 关键变更

- **SEQUENCE 修复（`14e2c84`）**：修复主键策略判断错误。
- **更新构造器整理（`3f69e8f`）**：完善 `setIncrement`、`setDecrement`。

---

## 1.7.7

> 发布日期：2024-07-03 ｜ 发布提交：`07e28ee` ｜ 升级路径：1.7.6 → 1.7.7

### 关键变更

- **雪花配置重命名（`db66b8a`）**：`SequenceConfigInterface` 更名为 `SnowflakeConfigInterface`。
- **日志与雪花算法优化（`db66b8a` / `e4551b4`）**。

---

## 1.7.6

> 发布日期：2024-06-06 ｜ 发布提交：`6deffe0` ｜ 升级路径：1.7.5 → 1.7.6

### 关键变更

- **自定义雪花节点配置（`8511fd8` / `bc53c83`）**：支持配置 `workerId`、`datacenterId`。
- **分页与批量插入优化（`4860d73` / `a43a0b3`）**。

---

## 1.7.5

> 发布日期：2024-04-22 ｜ 发布提交：`6ae28e8` ｜ 升级路径：1.7.4 → 1.7.5

### 关键变更

- **P6Spy 监控（`dbe7242`）**：新增按需加载的 SQL 监控能力。
- **Release 展示（`b868734`）**：增加发布信息展示。

---

## 1.7.4

> 发布日期：2024-04-21 ｜ 发布提交：`3d55142` ｜ 升级路径：1.7.3 → 1.7.4

### 类型概览

| 维度 | 内容 |
|------|------|
| 新增特性 | 独立 `@Id` 注解、数据库序列主键 |
| 破坏性变更 | `@Column` 不再承担主键标记和策略配置 |

### ⚠️ 破坏性变更（升级必读）

| 旧写法 | 新写法 |
|--------|--------|
| `@Column(value = "id", primaryKey = true, idType = IdType.ASSIGN_ID)` | `@Id(idType = IdType.ASSIGN_ID)` 与 `@Column("id")` 分开声明 |

### 关键变更

- **主键注解拆分（`99855b4`）**：新增 `@Id`，从 `@Column` 移除 `primaryKey`、`idType` 属性。
- **序列主键支持（`01e55e0`）**：`@Id` 可配置数据库序列 SQL。

### 升级检查清单

- [ ] 全局搜索 `primaryKey =` 与 `idType =`，从 `@Column` 迁移至 `@Id`。
- [ ] 使用序列主键时，确认 `@Id.value` 中的序列 SQL 与目标数据库兼容。

---

## 1.7.3

> 发布日期：2024-04-17 ｜ 发布提交：`06d7bf9` ｜ 升级路径：1.7.2 → 1.7.3

### 关键变更

- **分页扩展（`6814300` / `0dd000f` / `3628a64`）**：新增 `paginateMap` 并补充数据库分页适配。
- **更新表达式（`ab31d3d`）**：`LambdaUpdateCriteria`、`UpdateCriteria` 支持字段自增、自减。

---

## 1.7.2

> 发布日期：2024-04-16 ｜ 发布提交：`be27986` ｜ 升级路径：1.7.0 → 1.7.2

### 关键变更

- **多模块重构（`f91eca0`）**：项目拆分为 Boot Starter 与 Core 等模块。
- **配置与启动能力（`889dcf3`）**：支持 `DbType` 显式配置或从 JDBC URL 自动解析，支持 Banner 和动态版本号。
- **工具与安全（`da8b45f` / `13f39f7`）**：新增 `truncate` 并补充安全说明。

---

## 1.7.0

> 发布日期：2024-04-15 ｜ 发布提交：`0ac7e55` ｜ 升级路径：1.6.3 → 1.7.0

### 关键变更

- **Criteria 类型校验（`78c6096`）**：强化编译期错误发现能力。
- **快捷创建（`78c6096`）**：新增 `Criterias` 工具类。

---

## 1.6.3

> 发布日期：2024-04-14 ｜ 发布提交：`e34e012` ｜ 升级路径：1.6.2 → 1.6.3

### 关键变更

- **SQL 构造器重构（`f75ff9c`）**：增加缓存，减少反射调用。
- **主键约束（`8e412a4`）**：多主键场景仅取第一个注解，不支持复合主键。

---

## 1.6.2

> 发布日期：2024-04-11 ｜ 发布提交：`a67c22d` ｜ 升级路径：1.6.1 → 1.6.2

### 关键变更

- **插入主键回填重载（`800a835`）**：`insertReturnAutoIncrement` 增加调用方式。
- **逻辑组合优化（`1109d10`）**：改善 `and`、`or` 使用体验。

---

## 1.6.1

> 发布日期：2024-04-07 ｜ 发布提交：`955c64b` ｜ 升级路径：1.6.0 → 1.6.1

### 关键变更

- **工具扩展（`c44fc13` / `f57b026` / `68b02fe`）**：新增表名解析和便捷创建、输出方法。
- **JdbcTemplate 统一（`4e8fef6`）**：统一使用 `JdbcTemplate`；后续提交清理了未成熟的插件实现（`a797888`）。

---

## 1.6.0

> 发布日期：2024-04-05 ｜ 发布提交：`a39a83e` ｜ 升级路径：1.5.3 → 1.6.0

### 类型概览

| 维度 | 内容 |
|------|------|
| 重大重构 | 条件构造器拆分为查询、更新两个方向 |
| 新增特性 | 更新构造器 `set` |
| 升级风险 | 直接依赖旧 `LambdaCriteria` 类型的代码需编译验证 |

### 关键变更

- **构造器职责拆分（`82c310b`）**：新增 `QueryCriteria`、`LambdaQueryCriteria`、`UpdateCriteria`、`LambdaUpdateCriteria`。
- **自定义更新字段（`82c310b`）**：更新构造器新增 `set`，可构造更灵活的更新语句。
- **反射性能优化（`362d19a` / `79f76bc`）**：优化方法引用属性解析和 `SqlGenerator`。

### 升级检查清单

- [ ] 查询场景使用 `QueryCriteria` / `LambdaQueryCriteria`，更新场景使用 `UpdateCriteria` / `LambdaUpdateCriteria`。
- [ ] 如直接引用 `LambdaCriteria`，执行编译并按新类型层级调整。

---

## 1.5.3

> 发布日期：2024-04-01 ｜ 发布提交：`ba2d8a2` ｜ 升级路径：1.5.2 → 1.5.3

### ⚠️ 破坏性变更（升级必读）

- **异常类更名（`95ac5a2`）**：`JdbcException` 重命名为 `TinyJdbcException`。请更新 import、捕获逻辑和自定义异常处理代码。

### 关键变更

- **反射缓存优化（`041c6bf`）**：提高 `getFields`、`getMethods` 缓存性能，避免父子类同名字段重复。

---

## 1.5.2

> 发布日期：2024-04-01 ｜ 发布提交：`22bfa15` ｜ 升级路径：1.5.1 → 1.5.2

### 类型概览

| 维度 | 内容 |
|------|------|
| API 扩展 | 批量 ID 查询与删除支持数组 |
| 行为变化 | `selectOne` 多结果时抛出异常 |
| 数据类型变化 | `Page` 字段升级为 `Long` |

### 关键变更

- **数组入参（`5411b42`）**：`deleteByIds`、`selectByIds` 支持数组。
- **结果唯一性约束（`5c8074e`）**：`selectOne` 查询到多条记录时抛出异常，不再静默返回。
- **分页类型升级（`372f356`）**：`Page` 全部字段调整为 `Long`。

### 升级检查清单

- [ ] 确保调用 `selectOne` 的 SQL 具备唯一性；多结果场景改用列表查询。
- [ ] 如直接使用 `Page` 字段或构造参数，检查 `Integer` 到 `Long` 的类型适配。

---

## 1.5.1

> 发布日期：2024-03-29 ｜ 发布提交：`3c3305b` ｜ 升级路径：1.5.0 → 1.5.1

### 关键变更

- **查询字段选择（`b263387` / `94876ea`）**：构造器支持 `select` 指定查询字段。
- **映射行为调整（`da17ce0`）**：查询 SQL 不再生成 `AS` 别名，由 `BeanPropertyRowMapper` 进行驼峰映射；实体属性需遵循驼峰命名。

---

## 1.5.0

> 发布日期：2024-03-05 ｜ 发布提交：`970489b` ｜ 升级路径：1.4.9 → 1.5.0

### 关键变更

- **自定义 ID 生成器（`970489b`）**：支持在内置策略之外扩展主键生成方式。

---

## 1.4.9

> 发布日期：2023-11-22 ｜ 发布提交：`4ed2c96` ｜ 升级路径：1.4.8 → 1.4.9

### 关键变更

- **Spring Boot 3 适配（`4ed2c96`）**：提升 Spring Boot 基线版本并兼容 Spring Boot 3。

---

## 1.4.8

> 发布日期：2023-11-20 ｜ 发布提交：`0c00657` ｜ 升级路径：1.4.7 → 1.4.8

### 关键变更

- **Maven 中央仓库发布（`2e8224b`）**：组件发布方式和 GroupId 调整。
- **Criteria 参数化（`8e4637c`）**：条件构造器统一使用占位符，降低 SQL 注入风险。

---

## 1.4.7

> 发布日期：2023-11-12 ｜ 发布提交：`a8a78ed` ｜ 升级路径：1.4.6 → 1.4.7

### 关键变更

- **主键策略枚举化（`a8a78ed`）**：`@Column` 主键策略配置改用 `IdType`，减少配置冲突。

---

## 1.4.6

> 发布日期：2023-10-23 ｜ 发布提交：`2b048a5` ｜ 升级路径：1.4.5 → 1.4.6

### 关键变更

- **分页方言扩展（`ad024b0`）**：新增多种数据库分页方言。
- **分页修复（`89eddc7`）**：修复已知分页问题。

---

## 1.4.5

> 发布日期：2023-10-17 ｜ 发布提交：`ce349b6` ｜ 升级路径：1.4.4 → 1.4.5

### 关键变更

- **`Page` 直传分页（`7c34efb`）**：`paginate` 支持直接传入 `Page` 对象。

---

## 1.4.4

> 发布日期：2023-09-03 ｜ 发布提交：`f22dcc6` ｜ 升级路径：1.4.3 → 1.4.4

### 关键变更

- **字符串判断修复（`d9a35d4`）**：修复字符串相等判断问题，并简化空值判断（`4dd426b`）。

---

## 1.4.3

> 发布日期：2023-08-27 ｜ 发布提交：`c84924b` ｜ 升级路径：1.4.2 → 1.4.3

### 安全性变更

- **全表操作保护（`ebd771c`）**：`update`、`delete` 增加更严格校验，禁止无条件全表更新和删除。

---

## 1.4.2

> 发布日期：2023-08-16 ｜ 发布提交：`171948d` ｜ 升级路径：1.4.1 → 1.4.2

### 关键变更

- **主键策略扩展（`9753f68`）**：新增 MongoDB `ObjectId`。
- **雪花算法升级（`af9598f`）**：切换到新的 `Sequence` 实现。

---

## 1.4.1

> 发布日期：2023-08-10 ｜ 发布提交：`e319e58` ｜ 升级路径：1.4.0 → 1.4.1

### 关键变更

- **批量主键查询（`e319e58`）**：新增 `selectByIds`。

---

## 1.4.0

> 发布日期：2023-08-10 ｜ 发布提交：`a234783` ｜ 升级路径：1.3.0 → 1.4.0

### 关键变更

- **计数与存在性查询（`9181731`）**：新增 `selectCount`、`exists`。
- **参数替换修复（`1e98bf0`）**：由 `replace` 改为 `replaceFirst`，避免极端场景误替换。

---

## 1.3.0

> 发布日期：2023-08-05 ｜ 发布提交：`c022453` ｜ 升级路径：1.2.0 → 1.3.0

### 关键变更

- **Criteria 基类抽取（`69ac989`）**：抽取 `AbstractCriteria` 公共逻辑并增强条件构造器。

---

## 1.2.0

> 发布日期：2023-08-04 ｜ 发布提交：`5c42672` ｜ 升级路径：1.1.0 → 1.2.0

### 关键变更

- **条件扩展（`9b57d99` / `ffa9b44`）**：新增 `notLike`、`notBetweenAnd`。
- **分页方言（`df9f2be` / `0d978cd` / `5df148d`）**：新增 PostgreSQL、SQLite、H2。

---

## 1.1.0

> 发布日期：2023-08-02 ｜ 发布提交：`44a593c` ｜ 升级路径：1.0.0 → 1.1.0

### 关键变更

- **泛型化 DAO（`a1ac128`）**：大部分接口无需显式传递实体 `Class`。
- **条件构造器（`a112543` / `e4f6ae7`）**：新增并接入条件构造器，支持按条件删除（`44a593c`）。
- **工具与批量操作（`eeb2746` / `687df48`）**：新增 `replaceSqlParams`、`deleteByIds`。

---

## 1.0.0

> 发布日期：2023-07-30 ｜ 发布提交：`6c4c5fe` ｜ 升级路径：首次发布

### 类型概览

| 维度 | 内容 |
|------|------|
| 基础能力 | 实体 CRUD、分页、反射工具、主键策略 |
| API 调整 | `update` 更名为 `updateById` |

### 关键变更

- **实体 CRUD（`999d7b3`）**：提供基于实体的基础增删改查。
- **分页与主键（`ebbe56b` / `af0bd6e` / `aaf0418`）**：新增分页查询、ID 工具和多种主键策略。
- **方法命名（`5883155`）**：`update` 调整为 `updateById`，明确按主键更新语义。
