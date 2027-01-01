# tiny-jdbc 版本演进规划

> 基线版本：`2.1.0`（当前 `master`）。本文件是后续版本的执行清单，按版本逐项推进，每完成一项勾选一项并同步 `CHANGELOG.md`。
>
> 版本红线见 `AGENTS.md`：2.0.x / 2.1.x 保持 **Java 8 + Spring Framework 5.3.x / Spring Boot 2.7.x**，不破坏已有公共 API；破坏性变更只允许出现在 `2.2.0`。

## 总览

| 版本 | 主题 | 公共 API 兼容性 | 技术基线 | 核心产出 |
|---|---|---|---|---|
| **2.0.5**（未单独发布，变更已并入 2.1.0） | 测试与验证补强 + 现有功能优化 | ✅ 完全兼容 | Java 8 / Boot 2.7 | starter 自动配置测试、codegen 配置测试、`SQL.toSqlProvider()` 无状态单次渲染、空目录清理 |
| **2.1.0**（已发布：逻辑删除） | 逻辑删除 + 乐观锁 + 批量更新/删除增强 | ✅ 兼容新增（注解与新 API） | Java 8 / Boot 2.7 | `@LogicDelete`（已发布）、`updateByIds` / `updateBatch` / `deleteBatch`（已随 2.1.1 实现）、`@Version`（已撤回暂缓） |
| **2.1.1**（未发布） | 批量更新 / 批量删除增强（乐观锁已撤回） | ✅ 兼容新增（新 API） | Java 8 / Boot 2.7 | `updateByIds` / `updateBatch` / `deleteBatch` |
| **2.2.0** | Spring Boot 3 / Java 17 基线 | ❌ 破坏性（主版本） | Java 17 / Boot 3.x | `jakarta.*` 迁移、基线升级、2.x 遗留清理 |

---

## 一、2.0.5：测试与验证补强 + 现有功能优化

**目标**：补齐装配层与代码生成层的测试空白，解决两个已确认的运行时痛点（大 `IN` 超限、`SQL` 双渲染），不动任何已有公共方法签名。

### 1.1 测试与验证补强

- [x] **starter 自动配置测试（当前 2 main / 0 test，最高优先）**
  - 涉及：`tiny-jdbc-boot-starter/pom.xml`（新增 `spring-boot-test`、`spring-test`、`junit` 的 `test` scope 依赖，版本由 `spring-boot-dependencies` BOM 管理，不引入 JUnit 5）、新增 `tiny-jdbc-boot-starter/src/test/java/org/tinycloud/jdbc/TinyJdbcAutoConfigurationTest.java`
  - 用 `ApplicationContextRunner` 覆盖：
    - 默认装配：`TinyJdbcRuntime` / `IPageHandle` / `JdbcTemplateHelper` / `StatInterceptor`（受 `sql-stat-enabled` 控制）
    - 用户自定义 `TinyJdbcRuntime`、`SqlInterceptor`、`MetaObjectHandler`、`IdGeneratorInterface`、`SnowflakeConfigInterface` 时 `@ConditionalOnMissingBean` 生效、不叠加
    - `TinyJdbcProperties` 默认值与 `banner=false`、`sql-stat-enabled=true`、`batch-insert-mode` / `batch-insert-size` 绑定
    - `spring.factories` 与 `AutoConfiguration.imports` 双注册文件内容一致
    - 多 Spring 上下文之间 `TinyJdbcRuntime` 隔离（不共享静态状态）
  - 验收：starter 模块 `mvn -pl tiny-jdbc-boot-starter test` 通过，不再出现 `No tests to run`

- [x] **codegen 配置测试补齐（当前 10 main / 2 test）**
  - 涉及：`tiny-jdbc-codegen/src/test/java/.../CodeGeneratorTest.java`
  - 覆盖 2.0.4 新增的 6 项配置：排除表、表前后缀剥离、列忽略、覆盖备份、实体/DAO 类名格式、自动填充字段注释
  - 边界：`enableLombok=false` 生成 getter/setter；`dao.ftl` 主键类型 imports；`getColumns` 对 `_` / `%` 的 JDBC escape 转义
  - 验收：codegen 全量测试通过，新增断言均基于内存 `TableMeta`

- [x] **真库验证矩阵（可选 CI job，不混入普通单测）**
  - 涉及：`MysqlRealDbSmokeTest.java`、`tiny-jdbc-example/src/main/resources/application-mysql.yml`、README 测试章节
  - 将 `MysqlRealDbSmokeTest` 的 `-Dtinyjdbc.smoke=true` 运行方式写入 README；CI 中提供 MySQL 8 可选 job
  - 明确边界：Oracle / DB2 / PostgreSQL / SQL Server 方言仍只做 SQL 文本断言，真库执行由维护者手工验证，文档不得声称已验证
  - 验收：`mvn clean test` 默认跳过真库用例；显式开启时通过

- [x] **并发与事务回滚测试**
  - 涉及：`tiny-jdbc-core/src/test/java/org/tinycloud/jdbc/verify/SnowflakeIdVerifyMain.java`、`tiny-jdbc-example/src/test/.../ExampleApplicationTest.java`
  - 雪花 ID 多线程唯一性断言（内存即可，不连库）
  - 事务回滚用例在 H2 与 MySQL profile 下均通过
  - 验收：core 全量与 example 默认 H2 测试通过

### 1.2 现有功能优化（不改公共 API）

- [x] **大 `IN` 分片：已评估，暂不实施**
  - 评估结论：无真实需求依据（用户未报告过 1000+ 主键场景），且 `deleteByIds` 分片后不包事务会产生「删了一半」的静默部分成功，比原先直接报数据库上限错误更难排查；同时会扩张配置项与构造器重载。已实施的代码全部撤回，若将来确有需求应先明确删除的原子性语义再单独设计。

- [x] **`SQL.toSql()` / `getParameters()` 双渲染优化（无状态单次渲染）**
  - 现状：`SQL.java` 的 `toSql()` 与 `getParameters()` 各调用一次 `render()`，框架内部 13 处同时需要两者的入口重复渲染
  - 涉及：`SQL.java`（新增 `toSqlProvider()`）、`AbstractSqlSupport.java`（6 处）、`JdbcTemplateHelper.java`（7 处）、`SqlSingleRenderVerifyMain.java`
  - 设计：新增 `toSqlProvider()` 一次性渲染返回 `SqlProvider`，**不引入缓存状态与失效逻辑**；每次调用按当前状态重新渲染，链式追加条件天然正确，UNION 管道无需特判
  - 验收：`SQLBuilderVerifyMain` 92 项 + `SqlDslSecurityVerifyMain` 23 项 + `SqlSingleRenderVerifyMain` 4 项全通过

- [x] **代码与资源小清理**
  - 删除空目录 `tiny-jdbc-core/src/main/java/org/tinycloud/jdbc/id/idimpl/`
  - 核对 `CHANGELOG.md` 中遗留的「`（待发布）`」标记，已随 2.0.x 发布的改为对应版本号
  - 验收：无未使用 import / 无空目录 / 文档版本锚点一致

### 2.0.5 验收标准

- [x] 全 reactor `mvn clean test` 通过（core / starter / codegen / example）
- [x] starter 与 codegen 均不再出现 `No tests to run`
- [x] `CHANGELOG.md` 新增 `2.0.5` 章节，README 同步真库验证矩阵与测试命令

---

## 二、2.1.0：逻辑删除 + 乐观锁 + 批量更新/删除增强

**目标**：补齐业务 ORM 最常用的三项能力，全部通过**新增注解/配置/API** 实现，不修改 2.0.x 已有方法签名。

> `2.1.0` 已发布逻辑删除部分；2.1.3 批量更新/删除增强已实现，计划随 `2.1.1`（未发布）交付；
> 2.1.2 乐观锁经评估设计成熟度不足且场景较少，已撤回暂缓（代码/测试/文档均已移除）。

### 2.1.1 逻辑删除

- [x] **注解与元数据**
  - 新增 `annotation/LogicDelete.java`：字段级注解，`value = "1"`、`notDeleteValue = "0"`，按字段类型转换绑定值
  - 新增 `LogicDelete.deleteTimeField` 属性：指定逻辑删除时间字段名，删除时同步写入当前时间；支持 `LocalDateTime` / `Date` / `Long`（毫秒）/ `Integer`（秒）；字段不存在、与逻辑删除字段相同、`exist=false`、不支持类型均抛明确异常
  - `TableInfo` / `TableParserUtils` 解析并缓存逻辑删除元数据，重复 `@LogicDelete` 抛明确异常
  - 全局配置 `tiny-jdbc.logic-delete-value`：已评估暂不实施（`SqlAssembler` 为静态无状态，引入全局配置会破坏上下文隔离）

- [x] **SQL 组装全路径改造**
  - 涉及：`SqlAssembler.java` 全部 `build*` 方法（18 个），逐条核对：
    - `buildSelect*` / `buildSelectCount*`：自动追加 `AND deleted = 0`（已有 WHERE 用 `AND`，无 WHERE 用 `WHERE`）
    - `buildDelete*` / `buildDeleteById*`：转为 `UPDATE ... SET deleted = 1 WHERE ... AND deleted = 0`（声明了 `deleteTimeField` 时再追加 `delete_time = 当前时间`）
    - `buildUpdate*`：自动追加 `AND deleted = 0`
    - `buildInsert*` / `buildBatchInsert`：逻辑删除字段有默认值时自动填充
    - `SQL` 构造器：默认不自动改写；提供显式 `logicDelete()`（仅单表 select/update/delete，JOIN/UNION/from 子查询/INSERT 抛异常）；`JdbcTemplateHelper` 原生 SQL 不自动改写，README 写明边界
  - 必须与 `Criteria` 的 WHERE / HAVING 参数顺序（`getConditionParameters()`）兼容，防止参数错位

- [x] **回归测试与文档**
  - 新增 `LogicDeleteVerifyMain`（25 项）：覆盖 18 个 `build*` 方法、count 与分页一致性、参数顺序、空条件构造器被拒、`OR` 条件包裹、分组 + HAVING + ORDER BY + LIMIT 下 `deleted` 位置、`SQL` 构造器 `logicDelete()`（单表 / 别名 / 复杂结构拒绝）、`deleteTimeField`（5 条删除路径 + 4 种类型 + 元数据校验）与 `@Column(exist = false)` 校验
  - `ExampleApplicationTest` 增加真实 H2 用例；README 与 SQL.md 增加「逻辑删除」章节与用法边界
  - 验收：core 全量 + example H2 全通过；MySQL 真库冒烟 `MysqlRealDbSmokeTest` 已含逻辑删除用例（含 `OR` 条件与空条件保护）并在本机 MySQL 通过，Oracle / PostgreSQL / SQL Server 等方言仅做 SQL 文本断言

### 2.1.2 乐观锁（已撤回，暂缓）

> 2027-01-01 评估后撤回：设计成熟度不足、实际业务场景较少；`@Version` 注解、相关 SQL/执行逻辑、测试与文档均已移除，后续视需求重新设计。

- [ ] **注解与元数据**
  - 新增 `annotation/Version.java`（标注在版本字段，支持 `Integer` / `Long`）
  - `TableInfo.java` 解析版本列，与 `@Id` 一样做唯一性校验

- [ ] **更新路径改造**
  - 涉及：`SqlAssembler.buildUpdateByIdSql`、`buildUpdateByCriteriaSql`、`buildUpdateByLambdaCriteriaSql`、`buildDelete*`
  - 生成 `SET version = version + 1 ... WHERE id = ? AND version = ?`
  - 受影响行数为 0 时抛明确冲突异常（带实体类名与主键值）
  - `updateById` 的 `ignoreNulls=false` 分支不能把 `version` 字段覆盖为旧值

- [ ] **回归测试与文档**
  - 新增 `OptimisticLockVerifyMain`；example 增加冲突用例；README 增加「乐观锁」章节

### 2.1.3 批量更新 / 批量删除增强

- [x] **新增 API（只加不改）**
  - 涉及：`IObjectSupport.java`、`AbstractSqlSupport.java`
  - 建议签名（评审时定稿）：
    - `int updateByIds(Collection<? extends ID> ids, T entity)`：按主键集合批量更新非空字段
    - `int[] updateBatch(Collection<T> entities)`：逐实体按主键更新，复用现有 `BatchMode` 分派
    - `int deleteBatch(Collection<T> entities)`：按实体主键批量删除，或统一走 `deleteByIds`
  - 与刚完成的 `Collection<? extends ID>` 入参风格保持一致，支持 `List` / `Set`
  - 与 `batchInsert` 一样：**不提供内部事务边界**，`MULTI_VALUE` 类模式的返回值语义需在 javadoc 写清

- [x] **回归测试与文档**
  - 新增 `BatchUpdateDeleteVerifyMain`：SQL 组装、参数顺序、空集合/含 null 主键、两种 `BatchMode`、与逻辑删除组合
  - README 方法表与 example 补示例；`ExampleWebSmokeTest` 视接口暴露情况补冒烟
  - 验收：core 全量 + example H2 全通过

### 2.1.4 文档与版本收尾

- [x] `CHANGELOG.md` 新增 `2.1.1（未发布）` 章节，区分「新增特性 / 用法边界 / 已知限制」
- [x] `README.md`、`SQL.md` 同步新增注解、配置项与 API 说明
- [x] `tiny-jdbc-example` 为 2.1.1 逻辑删除与 2.1.3 批量更新/删除补可运行示例与断言（乐观锁已撤回，不在此列）

### 2.1.0 验收标准

- [x] 逻辑删除、批量更新/删除各有独立 `VerifyMain` 测试类 + example 集成用例（乐观锁已撤回，不在此列）
- [x] 全 reactor `mvn clean test` 通过，无公共 API 签名变更
- [x] 逻辑删除与批量更新/删除组合场景经 H2 验证，并在本机 MySQL 真库冒烟通过（文档如实标注）

---

## 三、2.2.0：Spring Boot 3 / Java 17 基线

**目标**：跟进生态基线，集中处理所有破坏性变更，独立大版本发布。

### 3.1 基线升级

- [ ] 根 `pom.xml`：`revision` → `2.2.0`、`maven.compiler.source/target` → `17`、`springboot.version` → `3.x`、`springframework.version` → `6.x`
- [ ] 依赖坐标迁移：`javax.sql.DataSource` → `jakarta.sql.DataSource`、`javax.annotation` → `jakarta.annotation`；核对 `spring.factories` 迁移为仅 `AutoConfiguration.imports`
- [ ] `p6spy`、`freemarker`、`slf4j`、`h2`、`mysql-connector-j` 版本随 Boot 3 BOM 对齐
- [ ] 代码语法中禁用项解除（`var` / `record` 等可按需使用，但不强制重写既有代码）

### 3.2 遗留清理与破坏性变更

- [ ] 统一 `batchInsert` 的 `int[]` 返回值语义（消除 `JDBC_BATCH` 与 `MULTI_VALUE` 的差异，或明确拆分为两种返回类型）
- [ ] 清理 2.0.x / 2.1.x 标记 `@Deprecated` 的兼容桥接与过时类型
- [ ] 复核 `AGENTS.md` 的项目约定（Java 8 红线、JUnit 4、Spring Boot 2.7）并整体改写为 2.2.0 基线
- [ ] `CHANGELOG.md` 单列「⚠️ 破坏性变更（升级必读）」与升级检查清单

### 3.3 测试与文档

- [ ] 全 reactor 在 Java 17 下 `mvn clean test` 通过
- [ ] `tiny-jdbc-example` 升级到 Boot 3 / Java 17，H2 与 MySQL profile 均验证
- [ ] README 版本要求、快速开始、示例工程章节同步更新
- [ ] 打 tag `v2.2.0` 并完成发布检查

### 2.2.0 验收标准

- [ ] 无任何 `javax.*` 残留
- [ ] 全 reactor 测试通过，破坏性变更全部写入 CHANGELOG 与升级检查清单

---

## 执行约定

1. **一次提交只做一件事**：功能修复与重构分开，测试补充单独提交；中文提交信息 `type(scope): 摘要`，正文分条列改动点，末尾注明验证结果。
2. **测试命名**：core 的测试类统一 `XxxVerifyMain`，放 `org.tinycloud.jdbc.verify`；codegen 用 `XxxTest`；example 用 `XxxTest` / `XxxSmokeTest`（确保被 surefire 默认规则收录）。
3. **验证要求**：改哪个模块至少跑该模块测试；涉及 `criteria` / `SqlAssembler` / 分页 / 主键生成 / 拦截器时跑 **core 全量**；每个版本收尾跑全 reactor `mvn clean test`。
4. **真库边界**：core 内存单测不连真库；涉及自增主键回写、方言真实执行、驱动类型转换、事务回滚的改动，必须如实说明「已通过 SQL 组装断言，但未在真实数据库上验证」，不得声称已验证。
5. **API 红线**：2.1.x 不改已有方法签名与语义、不删除已发布公开类型；确需破坏性变更先与维护者确认并写入 CHANGELOG。
6. **文档同步**：公共 API、配置项、用法边界变更时同步 `README.md`、`SQL.md`、`CHANGELOG.md`；本文件随版本推进更新勾选状态。
