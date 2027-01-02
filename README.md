# TinyJDBC

一个轻量、灵活、基于 Spring JDBC 的 ORM 框架。

## 1、简介

`tiny-jdbc` 是一款基于 `Spring JDBC` 精心打造的轻量、灵活且高性能的数据库 `ORM` 框架。它在继承 `Spring JDBC`
原有强大功能的基础上，进行了大量的增强和优化，为开发者提供了更加便捷、高效的数据库操作体验，让操作数据库这件事变得更加简单！

### 文档导航

- [快速开始](#2快速开始)：引入依赖、基础配置、实体与 DAO 定义。
- [逻辑删除](#logicdelete)：`@LogicDelete` 注解与自动改写规则。
- [事务与批量边界](#事务与批量边界)：事务由业务层控制、批量返回值语义。
- [示例工程](#示例工程)：Spring Boot 2.7 可运行示例（默认 H2，可切 MySQL）。
- [多数据源与分页方言边界](#多数据源与分页方言边界)：路由 DataSource、事务内切库限制与方言识别规则。
- [BaseDao CRUD 接口](#4basedao-crud接口说明)：实体、原生 SQL 与分页操作。
- [条件构造器](#5条件构造器criteria)：`QueryCriteria` 与 `UpdateCriteria` 的使用方式。
- [SQL 构建器指南](SQL.md)：参数化 SQL、表达式、分组与分页。
- [自动填充](#13字段自动填充metaobjecthandler)、[拦截器](#11拦截器机制)、[SQL 日志](#16sql日志打印分析)。

### 优势

- **轻量级**：除了 Spring JDBC 本身，再无任何第三方依赖，轻量可靠
- **性能高**：依托高性能的 Spring JDBC，在执行数据库操作时性能基本无损耗，能够满足高并发场景下的应用需求
- **功能强**：既支持原生 sql 操作，让开发者可以灵活编写复杂的 sql 语句；又支持实体类映射操作，通过简单的配置即可实现对象与数据库表的映射。BaseDao
里封装了大量的通用方法，配合强大灵活的条件构造器（Criteria）和SQL构造器（SQL），基本能满足各类使用需求。
- **支持 Lambda 形式调用**：条件构造器（Criteria）和SQL构造器（SQL）支持Lambda形式调用，编译期语法增强，无需再担心字段写错，提高代码的安全性和可维护性
- **支持主键自动生成**：内含多种主键生成策略，包括自增主键、UUID、雪花ID、NanoId、ULID 等，同时也支持自定义 ID 生成策略，满足不同业务场景下的主键生成需求。
- **支持多种数据库分页方言**：包括 MySQL、ORACLE、DB2、PostgreSql 等多种常用数据库，单库场景下无需额外配置，框架会自动识别数据库类型并采用相应的分页方言；多数据源场景的配置与方言识别规则见「多数据源与分页方言边界」。
- **同时支持 SpringBoot2 和 SpringBoot3**

### 支持数据库

- 分页插件目前支持 MySQL、MARIADB、ORACLE、DB2、PostgreSql、SQLite、H2、OceanBase、openGauss、informix、达梦数据库、人大金仓数据库、瀚高数据库、SQL Server 等常见数据库
- SQL Server 分页使用 `OFFSET/FETCH`（需原 SQL 带 `ORDER BY`）；仅支持 2012 及以上版本，2005/2008 不支持
- 其他操作（CRUD、条件构造、SQL 构建等）支持任何使用标准 SQL 的数据库

## 2、快速开始

### 引入Maven依赖

按 Spring Boot 版本选择对应 starter，三者使用同一 `tiny-jdbc.*` 配置项与同一套 core API：

| Spring Boot 版本 | starter 坐标 | Java 要求 |
|---|---|---|
| 2.7.x（含 Boot 3 下直接使用） | `tiny-jdbc-boot-starter` | Java 8+ |
| 3.x | `tiny-jdbc-boot3-starter` | Java 17+ |
| 4.x | `tiny-jdbc-boot4-starter` | Java 17+ |

```xml
<!-- Spring Boot 2.7.x -->
<dependency>
  <groupId>top.lxyccc</groupId>
  <artifactId>tiny-jdbc-boot-starter</artifactId>
  <version>2.2.0</version>
</dependency>

<!-- Spring Boot 3.x -->
<dependency>
  <groupId>top.lxyccc</groupId>
  <artifactId>tiny-jdbc-boot3-starter</artifactId>
  <version>2.2.0</version>
</dependency>

<!-- Spring Boot 4.x -->
<dependency>
  <groupId>top.lxyccc</groupId>
  <artifactId>tiny-jdbc-boot4-starter</artifactId>
  <version>2.2.0</version>
</dependency>
```

> 说明：`tiny-jdbc-boot-starter` 本身也可以在 Boot 3 项目中正常使用（自动配置双注册 + Spring 5→6 API 兼容）；`tiny-jdbc-boot3-starter` / `tiny-jdbc-boot4-starter` 提供的是编译期对齐各自 Boot 基线、构建期持续验证兼容性的明确坐标。Boot 3 线基于 Boot 3.5.x 编译验证，Boot 4 线基于 Boot 4.1.x 编译验证。

### application.yml参数配置

- **或application.properties**

```yaml
tiny-jdbc:
  # 是否打印 banner，默认 true
  banner: true
  # 分页方言对应的数据库类型，静态指定；未配置时仅在启动时自动识别一次
  db-type: mysql
  # 是否在每次分页时按当前数据源重新识别分页方言，默认 false
  # 各数据源方言不同时需设为 true；配置与识别规则见下方「多数据源与分页方言边界」
  open-runtime-db-type: false
  # 是否开启sql统计，默认false
  sql-stat-enabled: false
  # 是否打印sql执行结果，默认false
  sql-stat-result-enabled: false
  # 批量插入模式：JDBC_BATCH（默认，走 JdbcTemplate.batchUpdate）或 MULTI_VALUE（多值 INSERT，减少网络往返）
  batch-insert-mode: JDBC_BATCH
  # MULTI_VALUE 模式下，单条多值 INSERT 一次携带的最大行数
  batch-insert-size: 1000
```

#### 事务与批量边界

- **框架不创建事务边界**：所有 CRUD 走同一个 `JdbcTemplate`，通过 Spring `DataSourceUtils` 参与业务层 `@Transactional`；不提供内部事务、不改变传播行为、不覆盖用户的事务管理器。
- **`batchInsert` 无原子性保证**：分块循环执行（尤其 `MULTI_VALUE` 模式），中途失败会留下已提交的前几批。需要整批回滚时由业务层加 `@Transactional(rollbackFor = Exception.class)`。
- **`updateBatch` / `deleteBatch` / `updateByIds` 同样不提供事务边界**：批量更新中途遇到数据库异常时，已执行的行不会自动回滚；需要原子性由业务层加 `@Transactional`。
- **`batchInsert` 返回值是语句级影响行数**：`int[]` 来自 `JdbcTemplate.batchUpdate`，元素个数按实际执行的 SQL 语句数计算，不代表逐实体行数；部分驱动返回 `-2` 表示行数未知。不要用 `affected[i] == 1` 逐行判断成功。`updateBatch` 的返回数组则与实体集合一一对应，每项是对应实体的真实受影响行数。
- **自增主键不回写**：`batchInsert` 下自增主键不会回填实体；非自增策略（`ASSIGN_ID` / `NANO_ID` / `ULID` 等）会在批量前逐实体生成并回写。

#### 示例工程

仓库中的 `tiny-jdbc-example` 是 Spring Boot 2.7 可运行示例，默认 H2 内存库（MySQL 兼容模式），`mvn test` 会启动上下文并覆盖全部示例能力：

```bash
mvn -pl tiny-jdbc-example -am test                                # 默认 H2，51 个测试（16 基础 + 5 进阶 + 18 逻辑删除 + 2 逻辑删除 MySQL 模式冒烟 + 4 批量更新/删除 + 2 批量 MySQL 模式冒烟 + 1 SQL 渲染冒烟 + 3 Web 冒烟）
mvn -pl tiny-jdbc-example -am test -Dspring.profiles.active=mysql # 用本地 MySQL 跑同一套用例
mvn -pl tiny-jdbc-example -am install -DskipTests                 # 首次运行：先把依赖安装到本地仓库
mvn -pl tiny-jdbc-example spring-boot:run                         # 启动应用（默认 H2，端口 8080）
```

#### 真库验证矩阵

| 验证范围 | 方式 | 默认执行 |
|---|---|---|
| 内存 SQL 组装 / 行为断言 | `mvn clean test`（core / starter / codegen / example 默认 H2） | ✅ |
| 真实 MySQL 驱动行为（自增回写、方言分页、事务回滚、类型转换、逻辑删除、批量更新/删除） | `mvn -q -pl tiny-jdbc-core -Dtest=MysqlRealDbSmokeTest -Dtinyjdbc.smoke=true -Dtinyjdbc.smoke.url="jdbc:mysql://127.0.0.1:3306/xxl_job?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai" -Dtinyjdbc.smoke.user=root -Dtinyjdbc.smoke.password=123654 test` | ❌ 需显式开启；仅创建并清理临时表 `tiny_jdbc_smoke_user` 与 `tiny_jdbc_smoke_logic_user` |
| 真实 MySQL 示例全量 | `mvn -pl tiny-jdbc-example -am test -Dspring.profiles.active=mysql` | ❌ 需本地 MySQL 与环境变量 `MYSQL_USER` / `MYSQL_PASSWORD` |
| Oracle / DB2 / PostgreSQL / SQL Server 真库 | 维护者手工验证 | ❌ 单测仅断言生成的分页 SQL 文本 |

> core 单测为纯内存断言，不连接数据库；涉及真实驱动行为的结论必须以真库验证为准，不得凭单测宣称已验证。

MySQL 连接与建表脚本：
- 配置在 `tiny-jdbc-example/src/main/resources/application-mysql.yml`，默认 `127.0.0.1:3306`、独立库 `tiny_jdbc_example`，账号密码从环境变量 `MYSQL_USER` / `MYSQL_PASSWORD` 读取（默认分别为 `root` 和本地测试密码 `123654`，公开环境请通过环境变量覆盖）；
- 脚本 `db/init.sql` 会在启动时自动执行（`createDatabaseIfNotExist=true`），也可手动执行：`mysql -h127.0.0.1 -uroot -p < tiny-jdbc-example/src/main/resources/db/init.sql`。

示例覆盖的能力：

| 类别 | 内容 | 位置 |
|---|---|---|
| 基础 CRUD | `insert` / `insert(entity, ignoreNulls)` / `updateById` / `deleteById` / `selectById` / `selectByIds` / `selectByEntity` / `selectOne` / `selectAll` / `exists` / `count`、自增主键回写 | `UserService` |
| ID 集合入参 | `selectByIds` / `deleteByIds` 直接传 `List` / `Set` / 可变参数 | `getByIdsAsSet()` / `deleteByIdsAsSet()` |
| Criteria | 字符串版与 Lambda 版：`gte/in/between/like/orderByDesc`、嵌套 AND/OR、`whether` 可选条件、`GROUP BY` + `HAVING`、条件更新/删除、字段自增、count | `criteriaComplex()` / `groupByDeptWithHaving()` 等 |
| 高级 Criteria | `notIn` / `notBetween` / `isNotNull` / 投影查询、嵌套 OR | `criteriaAdvanced()` / `criteriaProjection()` |
| SQL 构造器 | 链式 select / insert / update / delete、Lambda 条件、`DISTINCT`、`limit`/`orderBy`、分页 | `sqlBuilder*()` |
| SQL 构造器进阶 | `LEFT JOIN` / `UNION` / `EXISTS` 子查询、`FuncBuilder.count()` 聚合 | `sqlBuilderJoin()` / `sqlBuilderUnion()` / `sqlBuilderExists()` / `sqlBuilderCount()` |
| 原生 SQL | `selectMap` / `selectSingleColumn` / `selectOneObject` / `paginateMap` / `update(sql, params)`、`JdbcTemplateHelper.selectMap` 分组统计与单值查询 | `selectMapRaw()` / `rawCount()` 等 |
| 分页 | 按条件 / 实体 / 原生 SQL / SQL 构造器四种入口，`total`/`pages` | `page()` / `pageByEntity()` / `pageBySql()` / `sqlBuilderPage()` |
| 批量 | `JDBC_BATCH` / `MULTI_VALUE` / 默认模式三种，均带 `@Transactional` | `batchInsert*()` |
| 批量更新/删除 | `updateByIds` 按主键集合更新非空字段、`updateBatch` 逐实体更新（两种 BatchMode）、`deleteBatch` 按实体主键批量删除 | `BatchUser` / `BatchUserService` / `ExampleBatchUpdateDeleteTest` / `ExampleMysqlModeBatchSmokeTest` |
| 自定义 SPI | 自定义 ID 生成器、插入/更新/条件更新自动填充、`@Order` SQL 拦截器 | `config/` 包、`ExampleMetaObjectHandler` |
| 手工获取 ID | 注入 `TinyJdbcRuntime` 取雪花 ID；`ObjectId` / UUID / NanoId / ULID | `nextSnowflakeId()` / `nextOtherIds()` |
| 内置主键策略 | `ASSIGN_ID` / `UUID` / `OBJECT_ID` / `NANO_ID` / `ULID` 五种实体主键策略，插入即回写 | `SnowflakeIdUser` / `UuidIdUser` 等实体与 `insert*User()` |
| 逻辑删除 | `@LogicDelete` 注解，删除转 UPDATE、查询自动过滤；覆盖全部 DAO、SQL 构造器、H2 MySQL 模式与 Web 端到端 | `LogicDeleteUser` / `LogicDeleteUserDao` / `ExampleLogicDeleteTest` / `ExampleMysqlModeLogicDeleteSmokeTest` / `ExampleLogicDeleteWebSmokeTest` |
| 事务 | 业务层 `@Transactional` 提交与回滚两种示范，框架不创建事务边界 | `createWithAudit()` / `createWithAuditRollback()` |

该模块已配置跳过 `maven-deploy-plugin` / `central-publishing` / `gpg` / `source` / `javadoc`，`mvn clean deploy` 不会把它发布到仓库。

#### SQL 统计配置

- `tiny-jdbc.sql-stat-enabled`：是否注册内置的 `StatInterceptor`，默认 `false`。
- `tiny-jdbc.sql-stat-result-enabled`：是否打印 SQL 的执行结果，默认 `false`；仅在 `sql-stat-enabled: true` 时生效。

建议生产环境保持 `sql-stat-result-enabled: false`。查询结果可能很大，也可能包含手机号、身份证号等敏感字段；开启后仅建议用于短时间排查问题。

#### 多数据源与分页方言边界

推荐把 Spring `AbstractRoutingDataSource`（或等价路由 `DataSource`）注册为唯一 / `@Primary` 的 `DataSource` Bean：`JdbcTemplate` 对内部切库无感，`@ConditionalOnSingleCandidate(DataSource.class)` 正常生效。若多个顶层 `DataSource` Bean 且无 `@Primary`，Boot 与 tiny-jdbc 自动配置都会退避，需自行装配 `JdbcTemplate`、`TinyJdbcRuntime`、`IPageHandle`、`JdbcTemplateHelper`。

##### 两个配置项的分工

| 配置 | 行为 |
| --- | --- |
| `open-runtime-db-type: false`（默认） | 启动时创建一个 `IPageHandle` 全局复用（`db-type` 优先，未配置则识别一次）；适合单库或各库方言相同。 |
| `open-runtime-db-type: true` | 每次分页重新识别并新建 `IPageHandle`，无缓存；适合各库方言不同。 |

识别依据：反射 `getUrl()` / `getJdbcUrl()`；路由 DataSource 无此方法时取当前路由库连接的 `getMetaData().getURL()`，按 **JDBC URL 前缀**匹配 `DbType`（非 `getDatabaseProductName()`）。

##### 方言不匹配的几种配置场景

① 默认模式 + 各库方言不同：方言不随路由变化（与事务无关）；② 动态识别失败静默回退 `tiny-jdbc.db-type`，兜底不符即错配，未配置则抛 `TinyJdbcException`；③ 相同 URL 前缀的异构库（如 `jdbc:postgresql://` 连 PG 与 openGauss）归为同一 `DbType`；④ `OTHER`、`SYBASE`、`HIVE2` 等不支持分页，显式抛异常。建议显式配置 `db-type`、开启动态识别或注册自定义 `IPageHandle`。

##### 其它注意事项

- 框架不创建事务边界、不参与数据源切换；路由 key 需在进入事务前设置，事务内切换无效（Spring 通用约束，与框架无关）。
- 多数据源 + 未配置 `db-type` + 默认模式：启动期在无路由上下文时取连接，未设 `defaultTargetDataSource` 可能启动失败；有默认库则固定其方言。
- 动态模式每次分页额外借还一次连接（事务内连接已绑定，不会真正借还），识别结果无缓存；分页 count 与数据查询为两条 SQL，快照一致性由业务事务与隔离级别决定（分页框架共性）。
- 分页查询请勿用 `last()` 再写 `LIMIT` / `FOR UPDATE`；原生 SQL 入口的 `ORDER BY` 与尾注释由调用方保证，框架不为此增加校验代码。

### 定义Entity实体类

- **实体类对应数据库的一张表**
- **实体类属性名必须使用`驼峰命名规则`，与数据库表字段一一映射**

```java

@Table("b_upload_file")
public class UploadFile implements Serializable {
    private static final long serialVersionUID = -1L;

    /**
     * @Id 注解用于标记表的主键，目前只支持单主键，请不要在多个属性上设置此注解，会导致程序出错
     *
     * idType: 主键ID策略，目前支持以下9种 AUTO_INCREMENT、INPUT、OBJECT_ID、ASSIGN_ID、UUID、SEQUENCE、CUSTOM、NANO_ID、ULID
     * value: 则代表的是sequence 序列的 sql 内容，idType=SEQUENCE时，必须设置此内容
     * <br/>
     * 注意！
     * 如果设置为 AUTO_INCREMENT 自增主键 的话，则此字段必须为Long
     * 如果设置为 UUID 的话，则此属性类型必须为String
     * 如果设置为 OBJECT_ID 的话，则此属性类型必须为String
     * 如果设置为 ASSIGN_ID 的话，则此属性类型必须为String或者Long
     * 如果设置为 SEQUENCE 的话，则此属性类型必须为Integer或者Long，且必须设置value属性为查询序列值的SQL
     * 如果设置为 CUSTOM 的话，则需要自己实现 IdGeneratorInterface 接口并注册为bean
     * 如果设置为 NANO_ID 的话，则此属性类型必须为String
     * 如果设置为 ULID 的话，则此属性类型必须为String
     *
     *
     * @Column 注解用于标记属性和表字段的对应关系
     */
    @Id(idType = IdType.AUTO_INCREMENT)
    @Column(value = "id")
    private Long id;

    /**
     * 文件id
     */
    @Column("file_id")
    private String fileId;

    /**
     * 文件原名称
     */
    @Column("file_name_old")
    private String fileNameOld;

    /**
     * 文件新名称
     */
    @Column("file_name_new")
    private String fileNameNew;

    /**
     * 文件路径
     */
    @Column("file_path")
    private String filePath;

    /**
     * 文件md5
     */
    @Column("file_md5")
    private String fileMd5;

    /**
     * 上传时间
     */
    @Column("created_at")
    private Date createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    // 其他 getter 和 setter 方法...
}
```

### 定义Dao类，继承自BaseDao

- **泛型一为对应实体类，泛型二实体类主键类型**

```java
import org.springframework.stereotype.Repository;
import org.tinycloud.jdbc.BaseDao;
import org.tinycloud.entity.UploadFile;

@Repository
public class UploadFileDao extends BaseDao<UploadFile, Long> {

    // 可添加自定义方法...
}
```

### Service层注入使用

```java
import org.springframework.stereotype.Service;
import org.tinycloud.dao.UploadFileDao;

@Service
public class UploadFileService {

    @Autowired
    private UploadFileDao uploadFileDao;
}
```

## 3、注解说明

#### @Table

- 描述：表名注解，标识实体类对应的表
- 使用位置：实体类

```java

@Table("b_upload_file")
public class UploadFile implements Serializable {
    private static final long serialVersionUID = -1L;

}
```


| 属性    | 类型     | 必须指定 | 默认值 | 描述      |
| ----- | ------ | ---- | --- | ------- |
| value | String | 是    | ""  | 对应数据库表名 |


#### @Id

- 描述：主键注解，标识实体类主键属性
- 使用位置：实体类属性

```java

@Table("b_upload_file")
public class UploadFile implements Serializable {
    private static final long serialVersionUID = -1L;

    @Id(idType = IdType.AUTO_INCREMENT)
    @Column(value = "id")
    private Long id;
}
```


| 属性     | 类型     | 必须指定 | 默认值          | 描述                                                         |
| ------ | ------ | ---- | ------------ | ---------------------------------------------------------- |
| idType | String | 是    | IdType.INPUT | 主键策略                                                       |
| value  | String | 否    | ""           | 若 idType 类型是 sequence， value 则代表的是sequence 序列的 sql 内容，此时必填 |


##### IdType主键策略说明


| 值              | 描述                                                            |
| -------------- | ------------------------------------------------------------- |
| INPUT          | 自行 set 主键值                                                    |
| AUTO_INCREMENT | 数据库 ID 自增                                                     |
| OBJECT_ID      | 自动设置 MongoDb objectId 作为主键值                                   |
| ASSIGN_ID      | 自动设置 雪花ID 作为主键值                                               |
| UUID           | 自动设置 UUID 作为主键值                                               |
| SEQUENCE       | 自动设置 调用序列SQL结果 作为主键值                                          |
| NANO_ID        | 自动设置 NanoId 作为主键值（21 位 url-safe 字符串）                             |
| ULID           | 自动设置 ULID 作为主键值（26 位、字典序可排序字符串，同一毫秒内单调递增）            |
| CUSTOM         | 自定义主键 ID 生成器，需自行实现 `IdGeneratorInterface`，详见[自定义 ID 生成器](#7自定义id生成器) |


#### @Column

- 描述：字段注解，标识实体类属性和字段的对应关系
- 使用位置：实体类属性

```java

@Table("b_upload_file")
public class UploadFile implements Serializable {
    private static final long serialVersionUID = -1L;

    @Id(idType = IdType.AUTO_INCREMENT)
    @Column(value = "id")
    private Long id;

    @Column("file_id")
    private String fileId;
}
```


| 属性    | 类型     | 必须指定 | 默认值 | 描述       |
| ----- | ------ | ---- | --- | -------- |
| value | String | 是    | ""  | 对应数据库字段名 |


#### @LogicDelete

- 描述：逻辑删除标记，标注在实体字段上后，`BaseDao` / `SqlAssembler` 自动改写该实体的 SQL
- 使用位置：实体类属性（每个实体最多一个）

```java
@Table("sys_user")
public class User {

    @Id(idType = IdType.AUTO_INCREMENT)
    @Column("id")
    private Long id;

    @Column("deleted")
    @LogicDelete(value = "1", notDeleteValue = "0")
    private Integer deleted;
}
```

| 属性            | 类型   | 必须指定 | 默认值 | 描述                    |
| ------------- | ---- | ---- | --- | --------------------- |
| value           | String | 否   | "1"  | 表示「已删除」的值                  |
| notDeleteValue  | String | 否   | "0"  | 表示「未删除」的值                  |
| deleteTimeField | String | 否   | ""   | 逻辑删除时间字段名（Java 字段名），删除时写入当前时间 |

注解值复用 `ConvertUtils.convert` 按字段类型自动转换（支持 `Integer` / `Long` / `Short` / `Boolean` / `BigDecimal` / `String` 等），
参数化绑定，不做字符串拼接。`Boolean` 字段下 `"1"` 视为 `true`、`"0"` 视为 `false`。

#### 逻辑删除时间字段（deleteTimeField）

通过 `@LogicDelete(deleteTimeField = "字段名")` 声明一个实体字段记录删除时刻；逻辑删除（delete 转为 UPDATE）时同步把该列更新为当前时间。

```java
@Column("deleted")
@LogicDelete(deleteTimeField = "deleteTime")
private Integer deleted;

@Column("delete_time")
private LocalDateTime deleteTime;   // 也支持 java.util.Date / Long（毫秒）/ Integer（秒）
```

| 支持类型 | 写入的值 |
|---|---|
| `LocalDateTime` | `LocalDateTime.now()` |
| `java.util.Date` | `new Date()` |
| `Long` | 毫秒时间戳 `System.currentTimeMillis()` |
| `Integer` | 秒时间戳 |

字段不存在、标在 `@Column(exist = false)` 字段上、与逻辑删除字段相同、或类型不在支持范围内，解析元数据时都会抛 `TinyJdbcException`。
`updateById` 会跳过该字段（与 `deleted` 一样由框架维护）；`insert` 按普通列写入（通常为 NULL）。

**自动改写规则**（仅当实体声明了 `@LogicDelete`）：

| 操作 | 改写结果 |
|---|---|
| `insert` / `batchInsert` | 逻辑删除列始终写入 `notDeleteValue`（不受 `ignoreNulls` 影响），并把该值回写到实体字段 |
| `selectById` / `selectByIds` / `select(entity)` / `select(criteria)` / `selectCount` / `paginate` | 自动追加逻辑删除过滤：`WHERE (原有条件) AND deleted = notDeleteValue` |
| `updateById` / `update(criteria)` / `update(lambdaCriteria)` | 同上；`updateById` 的实体更新跳过逻辑删除字段（与逻辑删除时间字段）；三者均无法更新 / 恢复已删除行 |
| `deleteById` / `deleteByIds` / `delete(entity)` / `delete(criteria)` | 转为 `UPDATE ... SET deleted = value[, delete_time = 当前时间] WHERE (原有条件) AND deleted = notDeleteValue` |
| `truncate` | 不变（DDL） |

参数顺序保持 SET → WHERE → 逻辑删除 → HAVING；同一条件构造器被 count 与 data 复用时逻辑删除条件只追加一次。

> 条件构造器中的**用户条件会被整体加括号**：逻辑删除条件固定以 `AND` 追加，若不加括号，
> 用户写的 `a = ? OR b = ?` 会因 `AND` 优先级更高变成 `a = ? OR (b = ? AND deleted = ?)`，
> 已删除数据仍会被查出来 / 更新到。空条件构造器的 `update` / `delete` 依然会被拒绝（禁止无条件全表操作）——
> 逻辑删除条件不能替代用户条件。

**边界**：`BaseDao` / `SqlAssembler` 入口自动改写；`SQL` 构造器默认不自动改写，可显式调用 `logicDelete()` 开启
（仅单表 `SELECT` / `UPDATE` / `DELETE`，JOIN / UNION / `from(subQuery)` / `INSERT` 会抛 `TinyJdbcException`；
WHERE 内的条件子查询如 `in(SQL)` / `exists(SQL)` 允许，只过滤主表，子查询自身不自动追加逻辑删除条件）；
`JdbcTemplateHelper` 原生 SQL 不自动改写，需要自行在 WHERE 中加 `deleted = 0`。

「恢复已删除记录」不属于自动改写范围：`updateById` / `update(criteria)` / `update(lambdaCriteria)` 均无法恢复已删除行（原因见下方已知限制）。
恢复请走 **SQL 构造器（不要调用 `logicDelete()`，保持默认不追加过滤）** 或原生 SQL，并同步清空删除时间字段：

```java
// 恢复：SQL 构造器默认不追加逻辑删除条件，切勿调用 logicDelete()
userDao.update(SQL.table(User.class).update()
        .set("deleted", 0)
        .set("delete_time", (Object) null)   // 若配置了 deleteTimeField，恢复时同步清理
        .where(c -> c.eq("id", 1L)));

// 或原生 SQL
jdbcHelper.update("UPDATE sys_user SET deleted = 0, delete_time = NULL WHERE id = ?", 1L);
```

**SQL 构造器显式开启逻辑删除**（默认关闭，不调用即保持原行为）：

```java
List<User> alive = userDao.select(SQL.table(User.class)
        .select().where(c -> c.eq(User::getStatus, 1))
        .logicDelete());            // → WHERE (status = ?) AND deleted = ?
```

> ⚠️ `logicDelete()` 只追加过滤条件；**`SQL` 构造器的 `delete()` 仍是物理 `DELETE`**，不会因 `logicDelete()`
> 变成软删除，也不会写 `deleteTimeField`。需要软删除请使用 `BaseDao.delete(...)`，切勿把 `logicDelete().delete()`
> 当作逻辑删除。

**已知限制**：

- **无法通过任何 DAO 更新入口恢复已删除记录**：
  - `updateById` 始终跳过逻辑删除字段与删除时间字段：即使实体把 `deleted` 设回 `0` 也不会写回（不报错但不生效；若实体除主键外只有该字段，会抛 `updateColumns can not null`）；
  - `update(criteria)` / `update(lambdaCriteria)` 虽然允许 `set("deleted", 0)`，但 WHERE 仍会追加 `AND deleted = notDeleteValue`，已删除行被过滤掉，实际更新 0 行；
  - 恢复请用 SQL 构造器（不调用 `logicDelete()`）或原生 SQL，并同步处理 `deleteTimeField` 对应列。
- `@LogicDelete` 只能标在持久化字段上，标在 `@Column(exist = false)` 字段上会抛 `TinyJdbcException`。
- `insert` / `batchInsert` 始终写入 `notDeleteValue` 并回写到实体字段，无法通过实体「插入即已删除」；需要该语义请用原生 SQL。
- 逻辑删除时间字段（`deleteTimeField`）的 `Integer` 类型是秒级时间戳（2038 年溢出），`Long` 为毫秒；精度或年限有要求时用 `LocalDateTime` / `Date`。


## 4、BaseDao CRUD接口说明

### 查询操作


| 方法                                                                              | 说明                                                    |
| ------------------------------------------------------------------------------- | ----------------------------------------------------- |
| `List<T> selectAll();`                                                          | 查询所有数据并返回实体类对象列表，类型使用的是xxxDao的类型                      |
| `<F> List<F> select(String sql, Class<F> classz, Object... params);`            | 根据给定的sql语句和实体类型和参数，查询数据并返回实体类对象列表                     |
| `List<T> select(String sql, Object... params);`                                 | 根据给定的sq语句l和参数，查询数据并返回实体类对象列表，类型使用的是xxxDao的类型          |
| `<F> F selectOne(String sql, Class<F> classz, Object... params);`               | 根据给定的sql语句和实体类型和参数，查询数据并返回一个实体类对象                     |
| `T selectOne(String sql, Object... params);`                                    | 根据给定的sql语句和参数，查询数据并返回一个实体类对象，类型使用的是xxxDao的类型          |
| `List<Map<String, Object>> selectMap(String sql, Object... params);`            | 根据给定的sql语句和参数，查询数据并返回Map<String, Object>列表            |
| `Map<String, Object> selectOneMap(String sql, Object... params);`               | 根据给定的sql语句和参数，查询数据并返回一个Map<String, Object>对象          |
| `<T> T selectForObject(String sql, Class<T> clazz, Object... params);`          | 根据给定的sql语句和实体类型和参数，查询数据并返回一个值（常用于查count）              |
| `Page<F> paginate(String sql, Class<F> clazz, Page<F> page, Object... params);` | 根据给定的sql语句和参数，执行分页查询，返回Page对象，类型使用的Class传入的自定义类型      |
| `Page<T> paginate(String sql, Page<T> page, Object... params);`                 | 根据给定的sql语句和参数，执行分页查询，返回Page对象，类型使用的是xxxDao的类型         |
| `T selectById(ID id);`                                                          | 根据主键ID值，查询数据并返回一个实体类对象，类型使用的是xxxDao的类型                |
| `List<T> selectByIds(Collection<? extends ID> ids);`                            | 根据主键 ID 集合查询实体对象列表，可传 `List` / `Set` 等任意集合         |
| `List<T> selectByIds(ID... ids);`                                               | 根据可变参数主键 ID 查询实体对象列表                                    |
| `List<T> select(T entity);`                                                     | 实体类里面非null的属性作为查询条件，查询数据库并返回实体类对象列表，类型使用的是xxxDao的类型   |
| `List<T> select(QueryCriteria<T> criteria);`                                    | 根据查询构造器查询，返回多条，类型使用的是xxxDao的类型                        |
| `List<T> select(LambdaQueryCriteria<T> lambdaCriteria);`                        | 根据查询构造器(lambda)查询，返回多条，查询数据并返回一个实体类对象，类型使用的是xxxDao的类型 |
| `T selectOne(T entity);`                                                        | 实体类里面非null的属性作为查询条件，查询数据并返回一个实体类对象，类型使用的是xxxDao的类型    |
| `T selectOne(QueryCriteria<T> criteria);`                                       | 根据查询构造器执行查询，返回一条，类型使用的是xxxDao的类型                      |
| `T selectOne(LambdaQueryCriteria<T> lambdaCriteria);`                           | 根据查询构造器(lambda)执行查询，返回一条，类型使用的是xxxDao的类型              |
| `Page<T> paginate(T entity, Page<T> page);`                                     | 根据实体类里面非null的属性作为查询条件，执行分页查询，返回Page对象，类型使用的是xxxDao的类型 |
| `Page<T> paginate(QueryCriteria<T> criteria, Page<T> page);`                    | 根据查询构造器执行分页查询，返回Page对象，类型使用的是xxxDao的类型                |
| `Page<T> paginate(LambdaQueryCriteria<T> lambdaCriteria, Page<T> page);`        | 根据查询构造器(lambda)执行分页查询，返回Page对象，类型使用的是xxxDao的类型        |
| `Long selectCount(QueryCriteria<T> criteria);`                                  | 根据查询构造器执行总记录数查询，返回符合条件的总记录数量                          |
| `Long selectCount(LambdaQueryCriteria<T> lambdaCriteria);`                      | 根据查询构造器(lambda)执行总记录数查询，返回符合条件的总记录数量                  |
| `boolean exists(QueryCriteria<T> criteria);`                                    | 根据查询构造器执行查询记录是否存在，返回true或者false                       |
| `boolean exists(LambdaQueryCriteria<T> lambdaCriteria);`                        | 根据查询构造器(lambda)执行查询记录是否存在，返回true或者false               |


### 插入操作


| 方法                                                                  | 说明                                                                                                                           |
| ------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------- |
| `int insert(String sql, Object... params);`                         | 根据提供的sql语句和提供的参数，执行插入                                                                                                        |
| `int insert(T entity);`                                             | 插入entity里的数据，忽略entity里值为null的属性，如果主键策略为assignId、uuid、objectId或custom，那将在entity里返回自动生成的主键值                                    |
| `int insert(T entity, boolean ignoreNulls);`                        | 插入entity里的数据，可选择是否忽略entity里值为null的属性，如果主键策略为assignId、uuid、objectId或custom，那将在entity里返回自动生成的主键值                               |
| `int[] batchInsert(Collection<T> collection);`                      | 批量插入给定的实例集合，默认忽略 null 值。返回的是**语句级影响行数**（来自 `JdbcTemplate.batchUpdate`），不等于逐行真实行数；部分驱动会返回 `-2`（未知）。注意：当忽略 null 值时，所有实例中非 null 的属性列必须一致，否则可能导致插入不正确。 |
| `int[] batchInsert(Collection<T> collection, boolean ignoreNulls);` | 批量插入给定的实例集合，可选择是否忽略 null 值。返回值语义同上（**语句级影响行数 / 可能为 `-2`**），不是逐实体行数。批量插入没有框架内部事务边界，需要原子性时由业务层加 `@Transactional`。 |
| `int[] batchInsert(Collection<T> collection, boolean ignoreNulls, BatchMode mode);` | 批量插入给定的实例集合，可选择是否忽略 null 值并指定批量模式（`JDBC_BATCH` / `MULTI_VALUE`）。`MULTI_VALUE` 将集合切块后生成单条多值 `INSERT ... VALUES (...),(...)`，减少网络往返与解析开销；`JDBC_BATCH` 走 `JdbcTemplate.batchUpdate`。批量插入下<b>自增主键不回写</b>到实体；非自增主键（`ASSIGN_ID` / `NANO_ID` / `ULID` 等）在批量前逐实体生成并回写。 |


### 更新操作


| 方法                                                                             | 说明                                                                  |
| ------------------------------------------------------------------------------ | ------------------------------------------------------------------- |
| `int update(String sql, Object... params);`                                    | 根据提供的SQL语句和提供的参数，执行修改                                               |
| `int updateById(T entity);`                                                    | 根据entity提供SET子句，主键值提供WHERE条件，执行修改，默认忽略entity里值为null的属性              |
| `int updateById(T entity, boolean ignoreNulls);`                               | 根据entity提供SET子句，主键值提供WHERE条件，执行修改，可选择是否忽略entity里值为null的属性           |
| `int update(UpdateCriteria<T> criteria);`                                      | 只根据条件构造器来构建，需配合.set方法来使用                                            |
| `int update(LambdaUpdateCriteria<T> criteria);`                                | 只根据条件构造器（lambda）来构建，需配合.set方法来使用                                    |
| `int updateByIds(Collection<? extends ID> ids, T entity);`                     | 按主键集合批量更新实体非空字段（`UPDATE ... SET 非空列=? WHERE id IN (...) [AND deleted=?]`）；逻辑删除实体自动过滤已删除行；不支持 null 主键集合/元素 |
| `int[] updateBatch(Collection<T> entities);`                                  | 批量按主键更新（默认忽略 null，使用运行时默认 `BatchMode`）；返回逐实体真实受影响行数（0 表示主键未命中）；不提供事务边界 |
| `int[] updateBatch(Collection<T> entities, boolean ignoreNulls);`             | 同上，可指定是否忽略 null 字段 |
| `int[] updateBatch(Collection<T> entities, boolean ignoreNulls, BatchMode mode);` | 批量按主键更新并显式指定模式：`JDBC_BATCH` 使用同一 SQL 调用 `batchUpdate`（要求各实体 SET 列一致）；`MULTI_VALUE` 因标准 SQL 无多值 UPDATE 形态，退化为逐实体执行（允许列集不同）；两者返回数组均与实体集合一一对应、为真实受影响行数 |


### 删除操作


| 方法                                              | 说明                                            |
| ----------------------------------------------- | --------------------------------------------- |
| `int delete(String sql, Object... params);`     | 根据提供的SQL语句和提供的参数，执行删除                         |
| `int deleteById(ID id);`                        | 根据主键ID进行删除，类型使用的是xxxDao<T, ID>的类型             |
| `int deleteByIds(Collection<? extends ID> ids);` | 根据主键ID集合进行删除，可传 `List` / `Set` 等任意集合，类型使用的是xxxDao<T, ID>的类型 |
| `int deleteByIds(ID... ids);`                   | 根据主键ID可变参数列表进行删除，类型使用的是xxxDao<T, ID>的类型       |
| `int delete(T entity);`                         | 根据entity里的属性值进行删除，entity里不为null的属性，将作为where参数 |
| `int delete(UpdateCriteria<T> criteria);`       | 根据条件构造器，将作为where参数                            |
| `int delete(LambdaUpdateCriteria<T> criteria);` | 根据条件构造器（lambda），将作为where参数                    |
| `int deleteBatch(Collection<T> entities);`      | 按实体主键批量删除：提取集合中各实体主键后等价于 `deleteByIds(ids)`；逻辑删除实体转为单条 UPDATE 并写 `delete_time`，物理删除执行单条 DELETE；含 null 实体/null 主键会抛异常 |


### DDL操作


| 方法                          | 说明                                                       |
| --------------------------- | -------------------------------------------------------- |
| `void execute(String sql);` | 使用提供的SQL语句，执行 DDL 操作（CREATE / ALTER / DROP / TRUNCATE 等） |
| `void truncate();`          | 清空表                                                      |


### 使用SQL构造器进行操作（`1.8.2`版本新增）


| 方法                                                         | 说明                                             |
| ---------------------------------------------------------- | ---------------------------------------------- |
| `int delete(SQL sql);`                                     | 根据提供的SQL构造器，执行删除操作                             |
| `int update(SQL sql);`                                     | 根据提供的SQL构造器，执行更新操作                             |
| `int insert(SQL sql);`                                     | 根据提供的SQL构造器，执行新增操作                             |
| `<F> List<F> select(String SQL, Class<F> classz);`         | 根据给定的SQL构造器和实体类型数，查询数据库并返回实体类对象列表              |
| `List<T> select(SQL sql)`                                  | 根据给定的SQL构造器，查询数据库并返回实体类对象列表，类型使用的是xxxDao的类型    |
| `Page<T> paginate(SQL sql, Page<T> page);`                 | 根据给定的SQL构造器，执行分页查询，返回Page对象，类型使用的是xxxDao的类型    |
| `Page<F> paginate(SQL sql, Class<F> clazz, Page<F> page);` | 根据给定的SQL构造器，执行分页查询，返回Page对象，类型使用的Class传入的自定义类型 |
| `T selectOne(SQL sql);`                                    | 根据给定的SQL构造器，查询数据并返回一个实体类对象，类型使用的是xxxDao的类型     |
| `<F> F selectOne(SQL sql, Class<F> clazz);`                | 根据给定的SQL构造器，查询数据并返回一个实体类对象，类型使用的Class传入的自定义类型  |
| `<F> F selectOneObject(SQL sql, Class<F> clazz);`          | 根据给定的SQL构造器，查询数据并返回单个结果对象，类型使用的Class传入的自定义类型   |


## 5、条件构造器（Criteria）

### 功能使用说明

#### 条件构造器(AbstractCriteria & AbstractLambdaCriteria)

> QueryCriteria(LambdaQueryCriteria) 和 UpdateCriteria(LambdaUpdateCriteria) 的父类
> 用于生成 sql 的 where 条件
>
> 其中带Lambda字样的构造器 是基于 Lambda 表达式的条件构造器，它允许你使用 Lambda 表达式来指定字段，避免了硬编码字段名的问题。

以下方法均有重载whether参数（第一个参数）后的方法，当whether=false时，不执行后面的条件，例如：`eq(boolean whether, String field, R value)`


| 方法                     | 说明                    | 普通示例                                       | lambda示例                                                 | 等价SQL                            |
| ---------------------- | --------------------- | ------------------------------------------ | -------------------------------------------------------- | -------------------------------- |
| eq                     | 等于 =                  | eq("name", "张三")                           | eq(User::getName, "张三")                                  | AND name = '张三'                  |
| notEq                  | 不等于 <>                | notEq("name", "张三")                        | notEq(User::getName, "张三")                               | AND name <> '张三'                 |
| isNull                 | 等于null                | isNull("name")                             | isNull(User::getName)                                    | AND name IS NULL                 |
| isNotNull              | 不等于null               | isNotNull("name")                          | isNotNull(User::getName)                                 | AND name IS NOT NULL             |
| lt                     | 小于 <                  | lt("name", "张三")                           | lt(User::getName, "张三")                                  | AND name < '张三'                  |
| lte                    | 小于等于 <=               | lte("name", "张三")                          | lte(User::getName, "张三")                                 | AND name <= '张三'                 |
| gt                     | 大于 >                  | gt("name", "张三")                           | gt(User::getName, "张三")                                  | AND name > '张三'                  |
| gte                    | 大于等于 >=               | gte("name", "张三")                          | gte(User::getName, "张三")                                 | AND name >= '张三'                 |
| in                     | SQL 的 IN 操作，接收非空 `Collection` | in("name", names)                           | in(User::getName, names)                                  | AND name IN ('张三','李四')          |
| notIn                  | SQL 的 NOT IN 操作，接收非空 `Collection` | notIn("name", names)                        | notIn(User::getName, names)                               | AND name NOT IN ('张三','李四')      |
| between                | BETWEEN 值1 AND 值2     | between("age", 10, 18)                     | between(User::getAge, 10, 18)                            | AND (age BETWEEN 10 AND 18 )     |
| notBetween             | NOT BETWEEN 值1 AND 值2 | notBetween("age", 10, 18)                  | notBetween(User::getAge, 10, 18)                         | AND (age NOT BETWEEN 10 AND 18 ) |
| like                   | LIKE '%值%'            | like("name", "张三")                         | like(User::getName, "张三")                                | AND name LIKE '%张三%'             |
| notLike                | NOT LIKE '%值%'        | notLike("name", "张三")                      | notLike(User::getName, "张三")                             | AND name NOT LIKE '%张三%'         |
| leftLike               | LIKE '%值'             | leftLike("name", "张三")                     | leftLike(User::getName, "张三")                            | AND name LIKE '%张三'              |
| notLeftLike            | NOT LIKE '%值'         | notLeftLike("name", "张三")                  | notLeftLike(User::getName, "张三")                         | AND name NOT LIKE '%张三'          |
| rightLike              | LIKE '值%'             | rightLike("name", "张三")                    | rightLike(User::getName, "张三")                           | AND name LIKE '张三%'              |
| notRightLike           | NOT LIKE '值%'         | notRightLike("name", "张三")                 | notRightLike(User::getName, "张三")                        | AND name NOT LIKE '张三%'          |
| or()                   | 改变下一个查询条件的连接方式为 OR    | or().eq("name", "张三")                      | or().eq(User::getName, "张三")                             | OR name = '张三'                   |
| or(Consumer consumer)  | OR 嵌套条件               | or(i -> i.eq("name", "张三").lt("age", 18))  | or(i -> i.eq(User::getName, "张三").lt(User::getAge, 18))  | OR (name = '张三' AND age < 18)    |
| and(Consumer consumer) | AND 嵌套条件              | and(i -> i.eq("name", "张三").lt("age", 18)) | and(i -> i.eq(User::getName, "张三").lt(User::getAge, 18)) | AND (name = '张三' AND age < 18)   |


#### 查询构造器(QueryCriteria & LambdaQueryCriteria)

> 继承自条件构造器，可额外自定义查询的排序和字段内容，查询接口适用


| 方法          | 说明                     | 普通示例                  | lambda示例                            | 等价SQL              |
| ----------- | ---------------------- | --------------------- | ----------------------------------- | ------------------ |
| orderBy     | 排序，true=desc,false=asc | orderBy("name", true) | orderBy(User::getName, true)        | ORDER BY name DESC |
| orderBy     | 升序排序                   | orderBy("name")       | orderBy(User::getName)              | ORDER BY name      |
| orderByDesc | 降序排序                   | orderByDesc("name")   | orderByDesc(User::getName)          | ORDER BY name DESC |
| select      | 设置查询字段                 | select("name", "age") | select(User::getName, User::getAge) | SELECT name,age    |
| last        | 直接在查询的最后添加一个 SQL 片段    | last("LIMIT 1")       | last("LIMIT 1")                     | LIMIT 1            |


##### QueryCriteria示例

```java
Collection<Integer> ids = Arrays.asList(1, 2, 3);

QueryCriteria<Person> criteria = new QueryCriteria<>();
criteria.lt("age", 28);
criteria.eq("created_at", new Date());
criteria.in("id", ids);
criteria.orderBy("age", true);
// 等价于 SELECT 所有字段 FROM person WHERE age < 28 AND created_at = '2023-08-05 17:31:26' AND id IN (1,2,3) ORDER BY age DESC

QueryCriteria<Person> criteria = new QueryCriteria<>();
criteria.select("id", "name");
criteria.lt("age", 28);
// 等价于 SELECT id,name FROM person WHERE age < 28
```

##### LambdaQueryCriteria示例

```java
Collection<Long> ids = Arrays.asList(1L, 2L, 3L);

LambdaQueryCriteria<UploadFile> criteria = new LambdaQueryCriteria<>();
criteria.lt(UploadFile::getFileId, "1000");
criteria.eq(UploadFile::getFileMd5, "b8394b15e02c50b508b3e46cc120f0f5");
criteria.in(UploadFile::getId, ids);
criteria.orderBy(UploadFile::getCreatedAt, true);
// 等价于 SELECT 所有字段 FROM b_upload_file WHERE file_id < '1000' AND file_md5 = 'b8394b15e02c50b508b3e46cc120f0f5' AND id IN (1,2,3) ORDER BY created_at DESC

LambdaQueryCriteria<UploadFile> criteria = new LambdaQueryCriteria<>();
criteria.select(UploadFile::getFileId, UploadFile::getFileMd5);
criteria.lt(UploadFile::getFileId, "1000");
// 等价于 SELECT file_id,file_md5 FROM b_upload_file WHERE file_id < '1000'
```

#### 更新构造器(UpdateCriteria & LambdaUpdateCriteria)

> 继承自条件构造器，可额外自定义更新的字段内容和值，更新接口适用


| 方法           | 说明     | 普通示例                   | lambda示例                      | 等价SQL             |
| ------------ | ------ | ---------------------- | ----------------------------- | ----------------- |
| set          | 设置更新字段 | set("name", "张三")      | set(User::getName, "张三")      | set name = '张三'   |
| setIncrement | 设置字段自增 | setIncrement("age", 1) | setIncrement(User::getAge, 1) | set age = age + 1 |
| setDecrement | 设置字段自减 | setDecrement("age", 1) | setDecrement(User::getAge, 1) | set age = age - 1 |


##### UpdateCriteria示例

```java
int num = projectInfoDao.update(new UpdateCriteria<TProjectInfo>()
        .set("created_at", new Date())
        .set("updated_by", "admin3")
        .eq("project_name", "批量项目1"));
// 等价于 UPDATE t_project_info SET created_at = '2023-08-05 17:31:26', updated_by = 'admin3' WHERE project_name = '批量项目1'

```

##### LambdaUpdateCriteria示例

```java
int num = projectInfoDao.update(new LambdaUpdateCriteria<TProjectInfo>()
        .set(TProjectInfo::getEnableAt, new Date())
        .set(TProjectInfo::getUpdatedBy, "admin2")
        .eq(TProjectInfo::getProjectName, "批量项目1"));
// 等价于 UPDATE t_project_info SET enable_at = '2023-08-05 17:31:26', updated_by = 'admin2' WHERE project_name = '批量项目1'

```

#### CriteriaBuilder的使用和示例

Tiny-Jdbc 提供了 CriteriaBuilder 类，它是一个静态工厂类，用于快速创建 QueryCriteria、LambdaQueryCriteria、UpdateCriteria 和
LambdaUpdateCriteria 的实例。使用 CriteriaBuilder 可以减少代码量，提高开发效率。

```java
 LambdaQueryCriteria queryCriteria = CriteriaBuilder.<TProjectInfo>lambdaQuery()
        .select(TProjectInfo::getId, TProjectInfo::getProjectName, TProjectInfo::getCreatedAt)
        .eq(TProjectInfo::getProjectName, "xxxx")
        .eq(TProjectInfo::getId, 1709630713614L);
```

## 6、SQL构造器（SQL）

Tiny-Jdbc 提供了 SQL 类，用于以链式方式构建参数化 SQL；构建完成后可直接传入 `BaseDao` 的 `select`、`insert`、`update` 或 `delete` 方法执行。

详细说明见 [SQL 构建器使用指南](SQL.md)。

## 7、自定义ID生成器

需要实现 IdGeneratorInterface 接口，并且声明为 Bean 供 Spring 扫描注入

### 方式一：使用@Component注册成bean

```java

@Component
public class CustomIdGeneratorInterface implements IdGeneratorInterface {

    @Override
    public Object nextId(Object entity) {
        // 可以将当前传入的class全类名来作为业务键,
        // 或者通过反射获取表名进行业务Id调用生成
        String bizKey = entity.getClass().getName();
        // 自定义ID生成策略，推荐最终返回值使用包装类
        Long id = ....;
        // 返回生成的id值即可.
        return id;
    }
}
```

### 方式二：在@Configuration配置类中注册

```java

@Bean
public IdGeneratorInterface idGenerator() {
    return new IdGeneratorInterface() {
        @Override
        public Object nextId(Object entity) {
            // 可以将当前传入的class全类名来作为业务键,
            // 或者通过反射获取表名进行业务Id调用生成
            String bizKey = entity.getClass().getName();
            // 自定义ID生成策略，推荐最终返回值使用包装类
            Long id = ....;
            // 返回生成的id值即可.
            return id;
        }
    };
}
```

## 8、自定义雪花ID算法数据中心标识和机器标识

需要实现 SnowflakeConfigInterface 接口，并且声明为 Bean 供 Spring 扫描注入

### 方式一：使用@Component注册成bean

```java

@Component
public class CustomSnowflakeConfigInterface implements SnowflakeConfigInterface {

    @Override
    public DatacenterAndWorkerProvider getDatacenterIdAndWorkerId() {
        DatacenterAndWorkerProvider provider = new DatacenterAndWorkerProvider();

        // 自定义datacenterId和workerId生成逻辑
        Long datacenterId = ....;
        Long workerId = ....;

        provider.setDatacenterId(datacenterId);
        provider.setWorkerId(workerId);
        return provider;
    }
}
```

### 方式二：在@Configuration配置类中注册

```java

@Bean
public SnowflakeConfigInterface snowflakeConfigInterface() {
    return new SnowflakeConfigInterface() {
        @Override
        public DatacenterAndWorkerProvider getDatacenterIdAndWorkerId() {
            DatacenterAndWorkerProvider provider = new DatacenterAndWorkerProvider();
            // 自定义datacenterId和workerId生成逻辑
            Long datacenterId = ....;
            Long workerId = ....;
            provider.setDatacenterId(datacenterId);
            provider.setWorkerId(workerId);
            return provider;
        }
    };
}
```

## 9、手工获取各类 ID

框架在插入时为 `@Id` 自动生成主键，业务代码若需要在其他地方单独取 ID，请按下文方式获取。

> ⚠️ 雪花 ID 请**始终使用注入的 `TinyJdbcRuntime`**，不要自行 `new SnowflakeId(...)`。
> 节点标识（workerId / datacenterId）由「MAC + 进程号」推导，同一进程内两份实例会得到相同节点标识，
> 因而会生成**重复 ID**。注入 `TinyJdbcRuntime` 可保证与框架内部使用同一个实例。

### 9.1 雪花 ID

`TinyJdbcAutoConfiguration` 已将 `TinyJdbcRuntime` 注册为 Bean，直接注入即可：

```java
@Service
public class OrderService {

    private final TinyJdbcRuntime tinyJdbcRuntime;

    // 构造器注入（推荐）
    public OrderService(TinyJdbcRuntime tinyJdbcRuntime) {
        this.tinyJdbcRuntime = tinyJdbcRuntime;
    }

    public String createOrderNo() {
        // 与 @Id(IdType.ASSIGN_ID) 内部使用同一个 SnowflakeId 实例
        long id = this.tinyJdbcRuntime.getSnowflakeId().nextId();
        return String.valueOf(id);
    }
}
```

字段注入方式（不推荐，仅作兼容说明）：

```java
@Autowired
private TinyJdbcRuntime tinyJdbcRuntime;
```

### 9.2 ObjectId

`ObjectId.nextId()` 是 `public static` 方法，直接调用即可，返回 24 位十六进制字符串：

```java
import org.tinycloud.jdbc.id.ObjectId;

String objectId = ObjectId.nextId();   // 例如：6ad6c4af80eb6203c6c06cd3
```

> 也可通过 `new ObjectIdGenerator().nextId((Object) null)` 获取，但注意入参必须显式转型为 `Object`，
> 否则 `null` 字面量会被重载解析选中 `nextId(IdContext)` 而抛出 NPE。推荐直接用 `ObjectId.nextId()`。

### 9.3 UUID

`UuidGenerator` 生成的是**去掉连字符的 32 位**字符串；若需要标准带连字符的 36 位 UUID，直接用 JDK 即可：

```java
import org.tinycloud.jdbc.id.generator.UuidGenerator;

// 32 位、无连字符，与 @Id(IdType.UUID) 生成的格式一致
String simpleUuid = (String) new UuidGenerator().nextId((Object) null);

// 36 位、带连字符，JDK 原生
String uuid = UUID.randomUUID().toString();

// 32 位、无连字符，JDK 原生（不依赖生成器）
String uuidWithoutHyphen = UUID.randomUUID().toString().replace("-", "");
```

> 同理，`new UuidGenerator().nextId(...)` 的入参必须显式转型为 `Object`；JDK 原生写法无此约束，可按需选择。

### 9.4 其他内置生成器

其余内置生成器同样是 `public` 类，均可直接实例化调用：

```java
import org.tinycloud.jdbc.id.generator.NanoIdGenerator;
import org.tinycloud.jdbc.id.generator.UlidGenerator;

// 21 位 url-safe 字符串
String nanoId = (String) new NanoIdGenerator().nextId((Object) null);

// 26 位、按字典序可排序
String ulid = (String) new UlidGenerator().nextId((Object) null);
```

### 9.5 小结

| ID 类型 | 推荐获取方式 | 返回 |
|---------|--------------|------|
| 雪花 ID | 注入 `TinyJdbcRuntime` → `getSnowflakeId().nextId()` | `long` |
| ObjectId | `ObjectId.nextId()` | 24 位 `String` |
| UUID（32 位） | `UUID.randomUUID().toString().replace("-", "")` | 32 位 `String` |
| UUID（36 位） | `UUID.randomUUID().toString()` | 36 位 `String` |
| NanoId | `new NanoIdGenerator().nextId((Object) null)` | 21 位 `String` |
| ULID | `new UlidGenerator().nextId((Object) null)` | 26 位 `String` |

## 10、无Entity实体类操作

Tiny-Jdbc 提供了 `JdbcTemplateHelper` 工具类，支持无实体类映射场景下的灵活数据操作。适用于：

- 无明确业务实体的统计分析场景（如数据大屏、聚合报表）
- 多表联合查询且无需实体映射的场景
- 临时性或灵活性较高的数据操作需求

### 核心优势

- **无需继承 BaseDao**：直接通过工具类调用，解耦实体依赖
- **支持复杂 SQL**：可执行任意自定义 SQL 语句
- **全操作覆盖**：包含查询、分页、插入、更新、删除等完整能力

#### 使用示例

通过 Spring 依赖注入使用，示例如下：

```java
@Repository
public class OtherDao {

    @Autowired
    private JdbcTemplateHelper helper;

  // 多表联合查询示例
  public List<DashboardVO> queryDashboardData() {
    String sql = "SELECT " +
            "p.id AS projectId, " +
            "p.name AS projectName, " +
            "COUNT(t.id) AS taskCount, " +
            "SUM(CASE WHEN t.status = 'COMPLETED' THEN 1 ELSE 0 END) AS completedCount " +
            "FROM t_project p " +
            "LEFT JOIN t_task t ON p.id = t.project_id " +
            "GROUP BY p.id";

    return helper.select(sql, DashboardVO.class);
  }

  // 分页查询示例
  public Page<ProjectInfo> paginateProjects(int pageNum, int pageSize) {
    Page<ProjectInfo> page = new Page<>(pageNum, pageSize);
    String sql = "SELECT id, name, create_time FROM t_project ORDER BY create_time DESC";
    return helper.paginate(sql, ProjectInfo.class, page);
  }

  // 插入操作示例
  public int createProject(Map<String, Object> projectData) {
    String sql = "INSERT INTO t_project (name, owner_id, status) VALUES (?, ?, ?)";
    return helper.insert(
            sql,
            projectData.get("name"),
            projectData.get("ownerId"),
            projectData.get("status")
    );
  }
}
```

## 11、拦截器机制

提供了环绕式拦截器机制，用于在执行 SQL 语句前后进行自定义操作。拦截器可在调用 `chain.proceed(request)` 前通过 `request.setStatement(sql, args)` 同时改写 SQL 和参数，也可在调用后观察执行结果。

多个拦截器按 Spring 的 `@Order` / `Ordered` 规则排序，按进入顺序嵌套执行；即先进入的拦截器最后退出。内置 `StatInterceptor` 由 `tiny-jdbc.sql-stat-enabled` 启用，是否打印执行结果由 `tiny-jdbc.sql-stat-result-enabled` 控制。

使用示例：

```java
@Component
public class StatInterceptor implements SqlInterceptor {
  private static final Logger log = LoggerFactory.getLogger(StatInterceptor.class);

  @Override
  public <R> R intercept(SqlRequest<R> request, SqlInterceptorChain<R> chain) {
    long startTime = System.nanoTime();
    try {
      R result = chain.proceed(request);
      log.info("执行SQL结果：{}", result);
      return result;
    } finally {
      log.info("执行SQL耗时：{}毫秒", (System.nanoTime() - startTime) / 1_000_000);
    }
  }
}
```

## 12、代码生成器

### tiny-jdbc-codegen

`tiny-jdbc-codegen` 可以根据数据库表结构生成 `Entity` 和 `Dao`，减少重复编码工作。

1. 引入依赖

```xml
<dependency>
    <groupId>top.lxyccc</groupId>
    <artifactId>tiny-jdbc-codegen</artifactId>
    <version>2.2.0</version>
</dependency>
```

1. 编写生成器启动类

```java
import org.tinycloud.jdbc.annotation.IdType;
import org.tinycloud.jdbc.codegen.CodeGenerator;
import org.tinycloud.jdbc.codegen.config.CodegenConfig;
import org.tinycloud.jdbc.codegen.config.DataSourceConfig;
import org.tinycloud.jdbc.codegen.config.PackageConfig;
import org.tinycloud.jdbc.codegen.config.StrategyConfig;

public class CodegenApplication {
    public static void main(String[] args) throws Exception {
        DataSourceConfig dataSourceConfig = DataSourceConfig.builder()
                .url("jdbc:mysql://127.0.0.1:3306/demo?useUnicode=true&characterEncoding=utf-8&serverTimezone=Asia/Shanghai&useInformationSchema=true")
                .username("root")
                .password("123456")
                .driverClassName("com.mysql.cj.jdbc.Driver")
                .build();

        PackageConfig packageConfig = PackageConfig.builder()
                .parent("com.example")
                .entity("entity")
                .dao("dao")
                .build();

        StrategyConfig strategyConfig = StrategyConfig.builder()
                .includeTables("t_user", "t_order")
                .useActualColumnNames(false)
                .enableLombok(true)
                .idType(IdType.ASSIGN_ID)
                .build();

        CodegenConfig config = CodegenConfig.builder()
                .dataSourceConfig(dataSourceConfig)
                .packageConfig(packageConfig)
                .strategyConfig(strategyConfig)
                .outputDir("generated")
                .author("tiny-jdbc")
                .build();

        new CodeGenerator(config).generate();
    }
}
```

1. 关键配置说明

- `includeTables`：必填，指定需要生成的表（支持多个）
- `useActualColumnNames`：`true` 时字段名与数据库列名保持一致，`false` 时自动转小驼峰
- `enableLombok`：是否给实体类添加 `@Data`
- `idType`：统一指定生成实体主键的 `@Id` 策略。不设置时（默认）生成器会根据主键列是否自增自动推断：自增 → `AUTO_INCREMENT`，非自增 → `INPUT`；显式设置则固定使用该策略。
- `outputDir`：生成目录，默认 `generated`

1. 生成结果

执行后会在 `outputDir` 下按包结构生成：

- 实体类：`xxx/entity/*.java`
- DAO 类：`xxx/dao/*Dao.java`

## 13、字段自动填充（MetaObjectHandler）

字段自动填充用于统一处理审计字段（如创建人、创建时间、更新人、更新时间）。

1. 实现填充处理器（可直接参考下面的示例 `AuditMetaObjectHandler`）

```java
package org.tinycloud.jdbc.fill;

import org.tinycloud.jdbc.criteria.TypeFunction;
import org.tinycloud.jdbc.criteria.update.LambdaUpdateCriteria;
import org.tinycloud.jdbc.criteria.update.UpdateCriteria;
import org.tinycloud.jdbc.util.LambdaUtils;
import org.tinycloud.jdbc.util.ReflectUtils;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * <p>
 * 审计字段自动填充示例
 * </p>
 * <p>
 * 使用说明：
 * 1. 将本类复制到你的业务项目中（可保留类名，也可自定义）。
 * 2. 注册为 Spring Bean（例如加上 @Component 或在 @Configuration 中通过 @Bean 返回）。
 * 3. 按你的登录上下文实现 {@link #currentUserId()} 方法。
 * </p>
 * <p>
 * 说明：
 * - 本类演示了实体新增/更新、criteria 更新、lambdaCriteria 更新四种场景。
 * - 为保证通用性，示例中先判断字段是否存在，再执行填充，避免无审计字段实体报错。
 * </p>
 *
 * @author liuxingyu01
 * @since 2026-04-18
 */
@Component
public class AuditMetaObjectHandler implements MetaObjectHandler {

    private static final String CREATE_USER_ID_FIELD = "createUserId";
    private static final String CREATE_TIME_FIELD = "createTime";
    private static final String UPDATE_USER_ID_FIELD = "updateUserId";
    private static final String UPDATE_TIME_FIELD = "updateTime";

    @Override
    public void insertFill(FillMetaObject metaObject) {
        Object entity = metaObject.getEntity();
        Long userId = currentUserId();
        LocalDateTime now = LocalDateTime.now();

        if (ReflectUtils.hasField(entity.getClass(), CREATE_USER_ID_FIELD)) {
            metaObject.fillIfNull(CREATE_USER_ID_FIELD, userId);
        }
        if (ReflectUtils.hasField(entity.getClass(), CREATE_TIME_FIELD)) {
            metaObject.fillIfNull(CREATE_TIME_FIELD, now);
        }
        if (ReflectUtils.hasField(entity.getClass(), UPDATE_USER_ID_FIELD)) {
            metaObject.fillIfNull(UPDATE_USER_ID_FIELD, userId);
        }
        if (ReflectUtils.hasField(entity.getClass(), UPDATE_TIME_FIELD)) {
            metaObject.fillIfNull(UPDATE_TIME_FIELD, now);
        }
    }

    @Override
    public void updateFill(FillMetaObject metaObject) {
        Object entity = metaObject.getEntity();
        Long userId = currentUserId();
        LocalDateTime now = LocalDateTime.now();

        if (ReflectUtils.hasField(entity.getClass(), UPDATE_USER_ID_FIELD)) {
            metaObject.strictUpdateFill(UPDATE_USER_ID_FIELD, userId);
        }
        if (ReflectUtils.hasField(entity.getClass(), UPDATE_TIME_FIELD)) {
            metaObject.strictUpdateFill(UPDATE_TIME_FIELD, now);
        }
    }

    @Override
    public <T> void updateCriteriaFill(UpdateCriteria<T> criteria, Class<T> entityClass) {
        if (ReflectUtils.hasField(entityClass, UPDATE_USER_ID_FIELD)) {
            if (!criteria.hasUpdateColumn("update_user_id")) {
                criteria.set("update_user_id", currentUserId());
            }
        }
        if (ReflectUtils.hasField(entityClass, UPDATE_TIME_FIELD)) {
            if (!criteria.hasUpdateColumn("update_time")) {
                criteria.set("update_time", LocalDateTime.now());
            }
        }
    }

    @Override
    public <T> void updateLambdaCriteriaFill(LambdaUpdateCriteria<T> criteria, Class<T> entityClass) {
        if (ReflectUtils.hasField(entityClass, UPDATE_USER_ID_FIELD)) {
            TypeFunction<T, ?> field = LambdaUtils.getLambdaGetter(entityClass, UPDATE_USER_ID_FIELD);
            if (!criteria.hasUpdateColumn(field)) {
                criteria.set(field, currentUserId());
            }
        }
        if (ReflectUtils.hasField(entityClass, UPDATE_TIME_FIELD)) {
            TypeFunction<T, ?> field = LambdaUtils.getLambdaGetter(entityClass, UPDATE_TIME_FIELD);
            if (!criteria.hasUpdateColumn(field)) {
                criteria.set(field, LocalDateTime.now());
            }
        }
    }

    /**
     * 获取当前登录用户ID（示例方法）
     * <p>
     * 请在业务项目中替换为你自己的上下文取值逻辑。
     * </p>
     */
    protected Long currentUserId() {
        return 0L;
    }

}

```

> 只要该 Bean 被 Spring 扫描到，框架启动时会自动注入并生效，无需额外配置。

1. 推荐审计字段命名

`AuditMetaObjectHandler` 默认按以下 Java 属性名填充：

- `createUserId`
- `createTime`
- `updateUserId`
- `updateTime`

示例实体（字段名可通过 `@Column` 映射到下划线风格列名）：

```java
@Table("t_demo")
public class DemoEntity {
    @Id(idType = IdType.INPUT)
    @Column("id")
    private Long id;

    @Column("create_user_id")
    private Long createUserId;

    @Column("create_time")
    private LocalDateTime createTime;

    @Column("update_user_id")
    private Long updateUserId;

    @Column("update_time")
    private LocalDateTime updateTime;
}
```

1. 自动填充生效范围

- `insert(entity)`、`insert(entity, ignoreNulls)`、`batchInsert(...)`：触发 `insertFill`
- `updateById(...)`：触发 `updateFill`
- `update(UpdateCriteria<T> criteria)`：触发 `updateCriteriaFill`
- `update(LambdaUpdateCriteria<T> criteria)`：触发 `updateLambdaCriteriaFill`

1. 填充覆盖规则

- 新增填充：默认“字段为 null 才填充”
- 更新填充：默认“有值就覆盖”
- 当你在 `UpdateCriteria/LambdaUpdateCriteria` 中已手动设置某个更新字段时，示例实现不会重复覆盖该字段

## 14、一些使用示例

1. 创建 ProjectInfoDao

```java
import org.example.entity.TProjectInfo;
import org.springframework.stereotype.Repository;
import org.tinycloud.jdbc.BaseDao;

@Repository
public class ProjectInfoDao extends BaseDao<TProjectInfo, Long> {

}
```

1. 注入 ProjectInfoDao

```java
@Autowired
private ProjectInfoDao projectDao;
```

1. 查询操作

```java
// 基础查询操作
// 查询所有的项目，返回列表
List<TProjectInfo> projectList = projectDao.select("select * from t_project_info order by created_at desc");

// 自定义返回类型，返回列表
List<ProjectInfoVo> projectList = projectDao.select("select * from t_project_info order by created_at desc", ProjectInfoVo.class);

// 查询所有的项目，返回列表
List<TProjectInfo> projectList = projectDao.select("select * from t_project_info order by created_at desc");

// 查询所以的项目，返回Map列表
List<Map<String, Object>> projectList = projectDao.selectMap("select * from t_project_info order by created_at desc");

// 查询id=1的项目，返回列表
List<TProjectInfo> projectList = projectDao.select("select * from t_project_info where id = ? ", 1);

// 模糊查询项目，返回列表
List<TProjectInfo> projectList = projectDao.select("select * from t_project_info where project_name like CONCAT('%', ?, '%')", "测试项目");

// 查询id=1的项目，返回对象
TProjectInfo project = projectDao.selectOne("select * from t_project_info where id = ? ", 1);

// 查询记录数
Integer count = projectDao.selectOneObject("select count(*) from t_project_info order by created_at desc", Integer.class));

// 分页查询id>100的记录，第一页，每页10个
Page<TProjectInfo> page = projectDao.paginate("select * from t_project_info order by created_at desc where id > ?", new Page<TProjectInfo>(1, 10), 100));
```

```java

// 查询id=3的项目信息列表
TProjectInfo project = new TProjectInfo();
project.setId(3L);

List<TProjectInfo> projectList = projectDao.select(project);

// 查询id=3的项目信息
TProjectInfo project = new TProjectInfo();
project.setId(3L);

Project project = projectDao.selectOne(project);

// 查询id=3的项目信息
TProjectInfo project = projectDao.selectById(3L);

// 查询id=3和id=4的项目信息
List<Long> ids = new ArrayList<Long>();
ids.add(3L);
ids.add(4L);
TProjectInfo project = projectDao.selectByIds(ids);

// 查询id=3的项目信息
LambdaQueryCriteria<TProjectInfo> criteria = new LambdaQueryCriteria<>().eq(Project::getId, 3L);
TProjectInfo project = projectDao.selectOne(criteria);

// 查询id=3的项目信息
QueryCriteria<TProjectInfo> criteria = new QueryCriteria<>().eq("id", 3L);
TProjectInfo project = projectDao.selectOne(criteria);

// 分页查询id=3的项目信息，第一页，每页10个
TProjectInfo project = new TProjectInfo();
project.setId(3L);
Page<TProjectInfo> page = projectDao.paginate(project, new Page<TProjectInfo>(1, 10));

// 分页查询id=3的项目信息，第一页，每页10个
QueryCriteria<TProjectInfo> criteria = new QueryCriteria<>().eq("id", 3L);

Page<TProjectInfo> page = projectDao.paginate(criteria, new Page<TProjectInfo>(1, 10));

// 根据条件构造器构建复杂查询条件
// 等价于 `SELECT id,project_name ,del_flag,created_by,updated_by,created_at AS createdAt,updated_at,remark FROM t_project_info WHERE created_by = 'admin' AND del_flag >= 0 AND id IN (1, 5) OR (remark NOT LIKE '%XXX%') ORDER BY created_at DESC`
List<Long> ids = new ArrayList<>();
ids.add(1L);
ids.add(5L);
LambdaQueryCriteria<TProjectInfo> criteria = new LambdaQueryCriteria<>()
        .eq(TProjectInfo::getCreatedBy, "admin")
        .gte(TProjectInfo::getDelFlag, 0)
        .in(TProjectInfo::getId, ids)
        .or(i -> i.notLike(TProjectInfo::getRemark, "XXX"))
        .orderBy(TProjectInfo::getCreatedAt, true);
List<TProjectInfo> projectList = projectDao.select(criteria);


// 根据条件构造器构建复杂查询条件
// 等价于：SELECT id,project_name,enable_at,remark,del_flag,created_by,updated_by,created_at,updated_at FROM t_project_info WHERE (del_flag = 1 AND project_name = 'xxx') OR (del_flag = 1 AND project_name = 'yyy') ORDER BY id
List<TProjectInfo> tProjectInfo2s = projectInfoDao.select(
        new QueryCriteria<TProjectInfo>()
                .and(i -> i.eq("del_flag", 1).eq("project_name", "xxx"))
                .or(i -> i.eq("del_flag", 1).eq("project_name", "yyy"))
                .orderBy("id"));

// 根据条件构造器查询记录数量，等价于 `SELECT COUNT(*) FROM t_project_info WHERE id = 1695713712801116162`
LambdaQueryCriteria<TProjectInfo> criteria = new LambdaQueryCriteria<>().eq(Project::getId, 1695713712801116162L);
Long count = projectDao.selectCount(criteria);

// 根据条件构造器查询记录是否存在，等价于 `SELECT COUNT(*) FROM t_project_info WHERE id = 1695713712801116162`，然后再判断结果count是否大于0
boolean result = projectDao.exists(CriteriaBuilder.<TProjectInfo>lambdaQuery().eq(Project::getId, 1695713712801116162L));

```

1. 新增操作

```java
// 使用sql插入一条数据
int result = projectDao.insert("insert t_into project_info(project_name, del_flag, remark) values (?,?,?)", "测试项目", 1, "XXXXXXX");

// 使用实体类插入一条数据，默认忽略null
TProjectInfo project = new TProjectInfo();
project.setProjectName("xxxx");
project.setDelFlag(1);
project.setCreatedBy("admin");
project.setRemark("XXXX");

int result = projectDao.insert(project);

// 获取生成的主键id，在主键策略为assignId、uuid或objectId时适用
Long id = project.getId();

// 使用实体类插入一条数据，不忽略null
int result = projectDao.insert(project, false);

// 获取生成的主键id，在主键策略为assignId、uuid或objectId时适用
Long id = project.getId();

// 使用实体类插入一条数据，并返回数据库自增的主键值，默认忽略null
int result = projectDao.insertReturnAutoIncrement(project);

// 批量插入实体集合，默认忽略null、使用运行时默认BatchMode；注意返回的是语句级影响行数，不代表逐实体真实行数，且批量下自增主键不回写实体
List<TProjectInfo> toInsert = new ArrayList<>();
toInsert.add(entity1);
toInsert.add(entity2);
int[] results = projectDao.batchInsert(toInsert);

// 批量插入并显式指定模式：MULTI_VALUE 把集合切块后生成单条多值 INSERT ... VALUES (...),(...)，减少网络往返（默认按 batchInsertSize 配置分块）；
// JDBC_BATCH 用同一SQL走 JdbcTemplate.batchUpdate，要求各实体生成的列集一致（否则抛异常）
int[] results2 = projectDao.batchInsert(toInsert, true, BatchMode.MULTI_VALUE);

```

> 批量插入没有框架内部事务边界，分块循环执行中途失败会留下已提交的前几批，需要整批回滚请由业务层加 `@Transactional`；非自增主键策略（`ASSIGN_ID` / `NANO_ID` / `ULID` 等）会在批量前逐实体生成并回写。

1. 更新操作

```java
// 使用sql插入一条数据
int result = baseDao.update("update project_info set project_name = ? where id=?",new Object[]{"测试项目", 1});

// 使用实体类更新一条数据，其中以主键Id值为where条件，默认忽略null，等价于 `update t_project_info set project_name='测试项目',del_flag=1,created_by='admin',remark='XXXX' where id=1`
TProjectInfo project = new TProjectInfo();
project.setId(1);
project.setProjectName("测试项目");
project.setDelFlag(1);
project.setCreatedBy("admin");
project.setRemark("XXXX");
int result = baseDao.updateById(project);

// 使用实体类更新一条数据，不忽略null，等价于 `update t_project_info set project_name='测试项目',del_flag=1,created_by='admin',remark='XXXX',updated_by=NULL,created_at=NULL,updated_at=NULL where id=1`
int result = baseDao.updateById(project, false);

// 根据条件构造器（Lambda）作为条件更新一条数据，默认忽略null，等价于 `update t_project_info set project_name='测试项目' where id=1`
TProjectInfo project2 = new TProjectInfo();
project2.setProjectName("测试项目");
LambdaUpdateCriteria<TProjectInfo> criteria = new LambdaUpdateCriteria<>().eq(TProjectInfo::getId(),1L);
int result = baseDao.update(project2, criteria);

// 根据实体类内容和条件构造器作为条件更新一条数据，默认忽略null，等价于 `update t_project_info set project_name='测试项目' where id=1`
UpdateCriteria<TProjectInfo> criteria = new UpdateCriteria<>().eq("id", 1L);
int result = update.update(project2, criteria);

// 根据实体类内容和条件构造器作为条件更新一条数据，不忽略null，等价于 `update t_project_info set project_name='测试项目',del_flag=NULL,created_by=NULL,remark=NULL,updated_by=NULL,created_at=NULL,updated_at=NULL where id=1`
UpdateCriteria<TProjectInfo> criteria = new UpdateCriteria<>().eq("id", 1L);
int result = update.update(project2, false, criteria);

// 只根据条件构造器作为条件更新一条数据，等价于 `update t_project_info set project_name='测试项目' where id=1`
UpdateCriteria<TProjectInfo> criteria = new UpdateCriteria<>().set("project_name", "测试项目").eq("id", 1L);
int result = baseDao.update(criteria);

// 只根据条件构造器（Lambda）作为条件更新一条数据，等价于 `update t_project_info set project_name='测试项目' where id=1`
LambdaUpdateCriteria<TProjectInfo> criteria = new LambdaUpdateCriteria<>().set(TProjectInfo::getProjectName, "测试项目").eq("id", 1L);
int result = baseDao.update(criteria);

// 按主键集合批量更新非空字段，等价于一条 SQL `update t_project_info set project_name=? where id in (1, 5)`；逻辑删除实体自动追加 `AND deleted=0` 过滤已删除行
List<Long> ids = new ArrayList<Long>();
ids.add(1L);
ids.add(5L);
TProjectInfo patch = new TProjectInfo();
patch.setProjectName("统一改名");
int result = baseDao.updateByIds(ids, patch);

// 批量按主键更新实体集合，默认忽略null、使用运行时默认BatchMode；返回数组与集合一一对应，每个元素是对应实体的真实受影响行数（0表示主键未命中）
List<TProjectInfo> entities = new ArrayList<>();
entities.add(entity1);
entities.add(entity2);
int[] results = baseDao.updateBatch(entities);

// 批量更新并显式指定模式：JDBC_BATCH 用同一SQL走 batchUpdate，要求各实体生成的SET列一致（否则抛异常，可换 MULTI_VALUE）；
// MULTI_VALUE 因标准SQL无多值UPDATE形态，退化为逐实体执行，允许各实体列集不同，但没有批量往返优化
int[] results2 = baseDao.updateBatch(entities, true, BatchMode.JDBC_BATCH);
```

> 批量更新没有框架内部事务边界，中途失败时已执行的行不会自动回滚，需要原子性请由业务层加 `@Transactional`。

1. 删除操作

```java
// 使用sql删除一条数据
int result = projectDao.delete("delete from t_project_info where id = ?", new Object[]{1});

// 根据实体类非null内容作为where条件删除一条数据，等价于 `delete from t_project_info where id = 1`
TProjectInfo project = new TProjectInfo();
project.setId(1);
int result = baseDao.delete(project);

// 根据主键id删除一条数据，等价于 `delete from t_project_info where id = 1`
int result = baseDao.deleteById(1L);

// 根据主键id列表删除多条数据，等价于 `delete from t_project_info where id in (1, 5)`
List<Long> ids = new ArrayList<Long>();
ids.add(1L);
ids.add(5L);
int result = baseDao.deleteByIds(ids);

// 根据主键id数组删除多条数据，等价于 `delete from t_project_info where id in (1, 5)`
int result = baseDao.deleteByIds(1L, 5L);

// 根据条件构造器（Lambda）作为查询条件删除一条数据，等价于 `delete from t_project_info where id = 1`
LambdaUpdateCriteria<TProjectInfo> criteria = new LambdaUpdateCriteria<>().eq(TProjectInfo::getId, 1L);
int result = baseDao.delete(criteria);

// 根据条件构造器作为查询条件删除一条数据，等价于 `delete from t_project_info where id = 1`
UpdateCriteria<TProjectInfo> criteria = new UpdateCriteria<>().eq("id", 1L);
int result = baseDao.delete(criteria);

// 按实体主键批量删除：提取集合中各实体主键后等价于 deleteByIds(ids)；
// 逻辑删除实体转为单条 UPDATE 并写 delete_time，物理删除执行单条 DELETE；集合内含null实体/null主键会抛异常
List<TProjectInfo> toDelete = new ArrayList<>();
toDelete.add(project1);
toDelete.add(project2);
int result = baseDao.deleteBatch(toDelete);
```

## 15、安全使用说明

值参数会以预编译参数绑定；表名、列名、排序字段、`last(...)` 片段和 `FuncExpr.of(String)` 等 SQL 结构不会自动参数化。

使用 `QueryCriteria`、`UpdateCriteria` 或 SQL 构建器时，应避免直接使用前端传入的字段名或 SQL 片段，防止`SQL注入`的风险。确有动态排序等需求时，应通过白名单映射外部字段；必要时可使用 `SqlInjectUtils` 做额外校验，但白名单仍是首选方案。

## 16、SQL日志打印分析

**该功能依赖 p6spy 组件，需进行配置后方可使用**

**注意！**

- driver-class-name 为 p6spy 提供的驱动类 com.p6spy.engine.spy.P6SpyDriver
- url 前缀为 jdbc:p6spy 跟着冒号为对应数据库连接地址
- 该插件有性能损耗，不建议在生产环境中使用。
- 更多参考 p6spy 官方文档： [https://p6spy.readthedocs.io/en/latest/index.html](https://p6spy.readthedocs.io/en/latest/index.html)

1. 引入 `p6spy` 依赖

```xml
<dependency>
    <groupId>p6spy</groupId>
    <artifactId>p6spy</artifactId>
    <version>最新版本</version>
</dependency>
```

1. `application.yml` 配置，注意url的中间多了个p6spy

```yaml
spring:
  datasource:
    driver-class-name: com.p6spy.engine.spy.P6SpyDriver
    url: jdbc:p6spy:mysql://127.0.0.1:3306/tiny_jdbc_test?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8
    ...
```

1. `spy.properties` 配置

请配置 `logMessageFormat=org.tinycloud.jdbc.p6spy.P6SpyLogger`

其余根据提示信息自定义修改

```properties
#################################################################
# P6Spy Options File                                            #
# See documentation for detailed instructions                   #
# http://p6spy.github.io/p6spy/2.0/configandusage.html          #
# https://p6spy.readthedocs.io/en/latest/configandusage.html    #
#################################################################
#################################################################
# MODULES                                                       #
#                                                               #
# Module list adapts the modular functionality of P6Spy.        #
# Only modules listed are active.                               #
# (default is com.p6spy.engine.logging.P6LogFactory and         #
# com.p6spy.engine.spy.P6SpyFactory)                            #
# Please note that the core module (P6SpyFactory) can't be      #
# deactivated.                                                  #
# Unlike the other properties, activation of the changes on     #
# this one requires reload.                                     #
#################################################################
#modulelist=com.p6spy.engine.spy.P6SpyFactory,com.p6spy.engine.logging.P6LogFactory,com.p6spy.engine.outage.P6OutageFactory
################################################################
# CORE (P6SPY) PROPERTIES                                      #
################################################################
# A comma separated list of JDBC drivers to load and register.
# (default is empty)
#
# Note: This is normally only needed when using P6Spy in an
# application server environment with a JNDI data source or when
# using a JDBC driver that does not implement the JDBC 4.0 API
# (specifically automatic registration).
#driverlist=
# for flushing per statement
# (default is false)
#autoflush=false
# sets the date format using Java's SimpleDateFormat routine.
# In case property is not set, milliseconds since 1.1.1970 (unix time) is used (default is empty)
#dateformat=
# prints a stack trace for every statement logged
#stacktrace=false
# if stacktrace=true, specifies the stack trace to print
#stacktraceclass=
# determines if property file should be reloaded
# Please note: reload means forgetting all the previously set
# settings (even those set during runtime - via JMX)
# and starting with the clean table
# (default is false)
#reloadproperties=false
# determines how often should be reloaded in seconds
# (default is 60)
#reloadpropertiesinterval=60
# specifies the appender to use for logging
# Please note: reload means forgetting all the previously set
# settings (even those set during runtime - via JMX)
# and starting with the clean table
# (only the properties read from the configuration file)
# (default is com.p6spy.engine.spy.appender.FileLogger)
#appender=com.p6spy.engine.spy.appender.Slf4JLogger
appender=com.p6spy.engine.spy.appender.StdoutLogger
#appender=com.p6spy.engine.spy.appender.FileLogger
# name of logfile to use, note Windows users should make sure to use forward slashes in their pathname (e:/test/spy.log)
# (used for com.p6spy.engine.spy.appender.FileLogger only)
# (default is spy.log)
#logfile=spy.log
# append to the p6spy log file. if this is set to false the
# log file is truncated every time. (file logger only)
# (default is true)
#append=true
# class to use for formatting log messages (default is: com.p6spy.engine.spy.appender.SingleLineFormat)
logMessageFormat=org.tinycloud.jdbc.p6spy.P6SpyLogger
# Custom log message format used ONLY IF logMessageFormat is set to com.p6spy.engine.spy.appender.CustomLineFormat
# default is %(currentTime)|%(executionTime)|%(category)|connection%(connectionId)|%(sqlSingleLine)
# Available placeholders are:
#   %(connectionId)            the id of the connection
#   %(currentTime)             the current time expressing in milliseconds
#   %(executionTime)           the time in milliseconds that the operation took to complete
#   %(category)                the category of the operation
#   %(effectiveSql)            the SQL statement as submitted to the driver
#   %(effectiveSqlSingleLine)  the SQL statement as submitted to the driver, with all new lines removed
#   %(sql)                     the SQL statement with all bind variables replaced with actual values
#   %(sqlSingleLine)           the SQL statement with all bind variables replaced with actual values, with all new lines removed
#customLogMessageFormat=%(currentTime)|%(executionTime)|%(category)|connection%(connectionId)|%(sqlSingleLine)
# format that is used for logging of the java.util.Date implementations (has to be compatible with java.text.SimpleDateFormat)
# (default is yyyy-MM-dd'T'HH:mm:ss.SSSZ)
#databaseDialectDateFormat=yyyy-MM-dd'T'HH:mm:ss.SSSZ
# format that is used for logging of the java.sql.Timestamp implementations (has to be compatible with java.text.SimpleDateFormat)
# (default is yyyy-MM-dd'T'HH:mm:ss.SSSZ)
#databaseDialectTimestampFormat=yyyy-MM-dd'T'HH:mm:ss.SSSZ
# format that is used for logging booleans, possible values: boolean, numeric
# (default is boolean)
#databaseDialectBooleanFormat=boolean
# Specifies the format for logging binary data. Not applicable if excludebinary is true.
# (default is com.p6spy.engine.logging.format.HexEncodedBinaryFormat)
#databaseDialectBinaryFormat=com.p6spy.engine.logging.format.PostgreSQLBinaryFormat
#databaseDialectBinaryFormat=com.p6spy.engine.logging.format.MySQLBinaryFormat
#databaseDialectBinaryFormat=com.p6spy.engine.logging.format.HexEncodedBinaryFormat
# whether to expose options via JMX or not
# (default is true)
#jmx=true
# if exposing options via jmx (see option: jmx), what should be the prefix used?
# jmx naming pattern constructed is: com.p6spy(.<jmxPrefix>)?:name=<optionsClassName>
# please note, if there is already such a name in use it would be unregistered first (the last registered wins)
# (default is none)
#jmxPrefix=
# if set to true, the execution time will be measured in nanoseconds as opposed to milliseconds
# (default is false)
#useNanoTime=false
#################################################################
# DataSource replacement                                        #
#                                                               #
# Replace the real DataSource class in your application server  #
# configuration with the name com.p6spy.engine.spy.P6DataSource #
# (that provides also connection pooling and xa support).       #
# then add the JNDI name and class name of the real             #
# DataSource here                                               #
#                                                               #
# Values set in this item cannot be reloaded using the          #
# reloadproperties variable. Once it is loaded, it remains      #
# in memory until the application is restarted.                 #
#                                                               #
#################################################################
#realdatasource=/RealMySqlDS
#realdatasourceclass=com.mysql.jdbc.jdbc2.optional.MysqlDataSource
#################################################################
# DataSource properties                                         #
#                                                               #
# If you are using the DataSource support to intercept calls    #
# to a DataSource that requires properties for proper setup,    #
# define those properties here. Use name value pairs, separate  #
# the name and value with a semicolon, and separate the         #
# pairs with commas.                                            #
#                                                               #
# The example shown here is for mysql                           #
#                                                               #
#################################################################
#realdatasourceproperties=port;3306,serverName;myhost,databaseName;jbossdb,foo;bar
#################################################################
# JNDI DataSource lookup                                        #
#                                                               #
# If you are using the DataSource support outside of an app     #
# server, you will probably need to define the JNDI Context     #
# environment.                                                  #
#                                                               #
# If the P6Spy code will be executing inside an app server then #
# do not use these properties, and the DataSource lookup will   #
# use the naming context defined by the app server.             #
#                                                               #
# The two standard elements of the naming environment are       #
# jndicontextfactory and jndicontextproviderurl. If you need    #
# additional elements, use the jndicontextcustom property.      #
# You can define multiple properties in jndicontextcustom,      #
# in name value pairs. Separate the name and value with a       #
# semicolon, and separate the pairs with commas.                #
#                                                               #
# The example shown here is for a standalone program running on #
# a machine that is also running JBoss, so the JNDI context     #
# is configured for JBoss (3.0.4).                              #
#                                                               #
# (by default all these are empty)                              #
#################################################################
#jndicontextfactory=org.jnp.interfaces.NamingContextFactory
#jndicontextproviderurl=localhost:1099
#jndicontextcustom=java.naming.factory.url.pkgs;org.jboss.naming:org.jnp.interfaces
#jndicontextfactory=com.ibm.websphere.naming.WsnInitialContextFactory
#jndicontextproviderurl=iiop://localhost:900
################################################################
# P6 LOGGING SPECIFIC PROPERTIES                               #
################################################################
# filter what is logged
# please note this is a precondition for usage of: include/exclude/sqlexpression
# (default is false)
#filter=false
# comma separated list of strings to include
# please note that special characters escaping (used in java) has to be done for the provided regular expression
# (default is empty)
#include=
# comma separated list of strings to exclude
# (default is empty)
#exclude=
# sql expression to evaluate if using regex
# please note that special characters escaping (used in java) has to be done for the provided regular expression
# (default is empty)
#sqlexpression=
#list of categories to exclude: error, info, batch, debug, statement,
#commit, rollback, result and resultset are valid values
# (default is info,debug,result,resultset,batch)
#excludecategories=info,debug,result,resultset,batch
#whether the binary values (passed to DB or retrieved ones) should be logged with placeholder: [binary] or not.
# (default is false)
#excludebinary=false
# Execution threshold applies to the standard logging of P6Spy.
# While the standard logging logs out every statement
# regardless of its execution time, this feature puts a time
# condition on that logging. Only statements that have taken
# longer than the time specified (in milliseconds) will be
# logged. This way it is possible to see only statements that
# have exceeded some high water mark.
# This time is reloadable.
#
# executionThreshold=integer time (milliseconds)
# (default is 0)
#executionThreshold=
################################################################
# P6 OUTAGE SPECIFIC PROPERTIES                                #
################################################################
# Outage Detection
#
# This feature detects long-running statements that may be indicative of
# a database outage problem. If this feature is turned on, it will log any
# statement that surpasses the configurable time boundary during its execution.
# When this feature is enabled, no other statements are logged except the long
# running statements. The interval property is the boundary time set in seconds.
# For example, if this is set to 2, then any statement requiring at least 2
# seconds will be logged. Note that the same statement will continue to be logged
# for as long as it executes. So if the interval is set to 2, and the query takes
# 11 seconds, it will be logged 5 times (at the 2, 4, 6, 8, 10 second intervals).
#
# outagedetection=true|false
# outagedetectioninterval=integer time (seconds)
#
# (default is false)
#outagedetection=false
# (default is 60)
#outagedetectioninterval=30
```

## 17、许可证

[Apache License 2.0](https://github.com/llllllxy/tiny-jdbc/blob/master/LICENSE) 免费用于个人和商业，请放心使用

## 18、免责声明

本项目为开源项目，仅供学习、研究、交流和参考使用。项目开发者及贡献者不对因使用本项目而产生的任何直接或间接损失承担责任。

### 1. 使用风险

本项目按“现状（AS IS）”提供，不提供任何形式的明示或暗示担保，包括但不限于适销性、特定用途适用性及非侵权性的保证。

用户应充分测试和评估本项目后再用于实际环境。因使用、修改、部署或传播本项目所造成的任何数据丢失、业务中断、经济损失、法律纠纷或其他后果，均由使用者自行承担责任。

### 2. 合法合规使用

使用者应遵守所在国家或地区的法律法规，不得利用本项目从事任何违法违规活动，包括但不限于：

* 侵犯他人知识产权；
* 侵犯个人隐私或数据安全；
* 网络攻击、恶意扫描或未经授权的系统访问；
* 传播违法、有害或不当内容；
* 其他违反法律法规的行为。

因使用者违法使用本项目而产生的一切责任由使用者自行承担，与项目作者及贡献者无关。

### 3. 第三方服务

本项目可能集成或依赖第三方服务、接口、软件或开源组件。对于第三方服务的可用性、安全性、准确性及合法性，项目作者不作任何保证，也不承担由此产生的责任。

### 4. 知识产权

本项目代码及文档遵循项目所声明的开源许可证进行发布。使用者在使用、修改或分发本项目时，应遵守相应开源许可证的要求。

除特别说明外，本项目中涉及的商标、品牌名称、企业名称等权利归其合法权利人所有。

### 5. 免责声明变更

项目维护者有权根据需要对本免责声明进行更新或修改。继续使用本项目即视为已阅读、理解并接受最新版本的免责声明内容。

### 6. 特别说明

对于因项目缺陷、功能异常、配置错误、兼容性问题、安全漏洞或第三方环境变化导致的任何损失，项目作者及贡献者均不承担责任。

使用本项目即表示您已充分理解并同意本免责声明的全部内容。
