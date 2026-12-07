# Instrument Portal 接口文档

> 版本 0.1.0。本文档由 [OpenAPI 契约](instrument-portal.openapi.json) 生成，覆盖全部 73 个契约接口；机器可读定义以 JSON 契约为准，两者不一致时以契约测试核对后的 JSON 为准。

## 通用约定

- **基础路径**：部署网关地址，路径已含前缀。管理端走 `/api/admin`，官网走 `/api/public`。
- **认证**：管理接口默认 `Authorization: Bearer <token>`（登录返回的 JWT）。匿名接口：全部 `/api/public/*`，以及 `GET /api/admin/captchaImage`、`POST /api/admin/login`。
- **响应包络**：所有 JSON 响应含 `code`、`msg`、`data`，成功 `code=200`。分页接口 `data` 是数组，顶层另含 `total`。后台每页默认 10 条，可选 10/20/50；官网产品列表固定 12 条。
- **错误响应**：`code` 与 HTTP 状态码一致，`data.reason` 供程序识别，`data.fields` 为字段级校验提示。见[错误响应](#错误响应)。
- **时间**：时间戳带时区偏移；日期查询按 Asia/Shanghai 业务日期，起止日期均包含在内。
- **下载**：CSV/XLSX 导出成功时直接返回二进制文件。
- **留言**：访客留言使用共享收件箱，按留言操作权限授权；电话按规范化后的完整号码精确查询；咨询产品名最多 100 字。

## 目录

- [官网产品](#官网产品)（5 个接口）
- [资源上传与预览](#资源上传与预览)（4 个接口）
- [官网留言](#官网留言)（2 个接口）
- [产品分类管理](#产品分类管理)（7 个接口）
- [产品管理](#产品管理)（7 个接口）
- [访客管理](#访客管理)（6 个接口）
- [管理会话](#管理会话)（6 个接口）
- [后台用户](#后台用户)（13 个接口）
- [后台角色](#后台角色)（10 个接口）
- [后台菜单](#后台菜单)（7 个接口）
- [部门与字典](#部门与字典)（6 个接口）
- [数据结构](#数据结构)
- [错误响应](#错误响应)
- [框架保留接口（不在 OpenAPI 契约内）](#框架保留接口不在-openapi-契约内)

## 官网产品

### 读取官网图片

`GET /api/public/assets/images/{id}`

认证：**匿名**；实现方式：`portal-new`。

仅返回仍关联到可见分类或已上架可见产品的图片。响应禁止缓存。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| id | path | string | 是 | 最长 19 |

**成功响应（200）**

二进制下载（`image/jpeg`、`image/png`），成功时直接返回文件内容。

**错误响应**：400、404、500（含义见[错误响应](#错误响应)）。

### 获取官网产品分类

`GET /api/public/categories`

认证：**匿名**；实现方式：`portal-new`。

返回最多三级的可见分类。节点及其所有祖先均须启用且未删除。同级按排序值、创建时间、ID 排列。

**成功响应（200）**

`data`：[PublicCategory](#publiccategory) 数组

**错误响应**：400、500（含义见[错误响应](#错误响应)）。

### 获取首页产品分组

`GET /api/public/home/product-groups`

认证：**匿名**；实现方式：`portal-new`。

按一级分类排列，每组最多返回 4 件最新上架的可见产品。无可见产品的组省略。

**成功响应（200）**

`data`：[HomeProductGroup](#homeproductgroup) 数组

**错误响应**：400、500（含义见[错误响应](#错误响应)）。

### 分页搜索官网产品

`GET /api/public/products`

认证：**匿名**；实现方式：`portal-new`。

只返回可见产品。支持叠加关键字和分类条件。按显示排序升序、上架时间倒序、ID 倒序。无匹配结果时 data=[]、total=0。同一 IP 每分钟最多 240 次，超出返回 429；限流组件不可用时放行。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| categoryId | query | string | 否 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| keyword | query | string | 否 | 产品名称包含匹配；最长 100 |
| pageNum | query | integer | 否 | 从 1 开始，每页固定 12 条；默认 `1`；最小 1 |

**成功响应（200）**

分页接口：`data` 为数组，顶层另含 `total`（筛选后总条数）。

`data`：[PublicProductCard](#publicproductcard) 数组

**错误响应**：400、404、429、500（含义见[错误响应](#错误响应)）。

### 获取官网产品详情

`GET /api/public/products/{id}`

认证：**匿名**；实现方式：`portal-new`。

返回分类路径和有序详情图。相关产品为同分类其他可见产品，最多 4 件。草稿或已删除产品返回 PRODUCT_NOT_FOUND。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| id | path | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**成功响应（200）**

`data`：[PublicProductDetail](#publicproductdetail)

**错误响应**：400、404、500（含义见[错误响应](#错误响应)）。

## 资源上传与预览

### 读取已上传的管理图片

`GET /api/admin/assets/images/{id}`

认证：Bearer Token；权限码：`catalog:category:add`、`catalog:category:edit`、`catalog:category:query`、`catalog:product:add`、`catalog:product:edit`、`catalog:product:query`、`catalog:product:preview`；实现方式：`portal-new`。

按图片用途检查管理权限。可预览已上传、尚未绑定到产品或分类的图片。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| id | path | string | 是 | 最长 19 |

**成功响应（200）**

二进制下载（`image/jpeg`、`image/png`），成功时直接返回文件内容。

**错误响应**：400、401、403、404、500（含义见[错误响应](#错误响应)）。

### 上传分类或产品图片

`POST /api/admin/assets/images`

认证：Bearer Token；权限码：`catalog:category:add`、`catalog:category:edit`、`catalog:product:add`、`catalog:product:edit`；实现方式：`portal-new`。

一次上传一张 JPG 或 PNG，单张最大 5 MiB。按用途校验对应的新增或编辑权限。返回 assetId，产品或分类保存时提交资源 ID。

**请求体**（`multipart/form-data`）

字段：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| file | string(binary) | 是 | 文件内容 |
| purpose | string | 是 | 分类封面、产品主图或产品详情图；枚举：`CATEGORY_COVER` / `PRODUCT_MAIN` / `PRODUCT_DETAIL` |

**成功响应（200）**

`data`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| assetId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| previewUrl | string | 是 | HTTPS 地址或同源相对路径；示例 `https://cdn.example.com/instruments/1001.png` |
| contentType | string | 是 | 图片 MIME 类型；枚举：`image/jpeg` / `image/png` |
| sizeBytes | integer | 是 | 文件字节数；最大 5242880，最小 1 |

**错误响应**：400、401、403、413、415、500（含义见[错误响应](#错误响应)）。

### 预览后台产品

`GET /api/admin/catalog/products/{id}/preview`

认证：Bearer Token；权限码：`catalog:product:query`；实现方式：`portal-new`。

预览可读取当前有管理权限的草稿或下架产品。图片使用授权访问地址。已发布产品也可直接打开官网详情。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| id | path | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**成功响应（200）**

`data`：[PublicProductDetail](#publicproductdetail)

**错误响应**：400、401、403、404、500（含义见[错误响应](#错误响应)）。

### 上传后台用户头像

`POST /api/admin/assets/avatars`

认证：Bearer Token；权限码：`system:user:add`、`system:user:edit`；实现方式：`portal-new`。

任一权限即可上传。接受 JPG、PNG，单张最大 2 MiB。保存后台用户时把返回的 url 写入 avatar。

**请求体**（`multipart/form-data`）

字段：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| file | string(binary) | 是 | 文件内容 |

**成功响应（200）**

`data`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| url | string | 是 | HTTPS 地址或同源相对路径；示例 `https://cdn.example.com/instruments/1001.png` |
| contentType | string | 是 | 图片 MIME 类型；枚举：`image/jpeg` / `image/png` |
| sizeBytes | integer | 是 | 文件字节数；最大 2097152，最小 1 |

**错误响应**：400、401、403、413、415、500（含义见[错误响应](#错误响应)）。

## 官网留言

### 获取留言图形验证码

`GET /api/public/messages/captcha`

认证：**匿名**；实现方式：`portal-new`。

验证码与后台登录验证码分别管理。获取新图形验证码后，表单提交使用对应挑战 ID。

**成功响应（200）**

`data`：[PublicCaptcha](#publiccaptcha)

**错误响应**：400、429、500、503（含义见[错误响应](#错误响应)）。

### 提交官网咨询

`POST /api/public/messages`

认证：**匿名**；实现方式：`portal-new`。

匿名提交。服务端记录来源、可信代理链路获取的 IP 及提交时间，将留言保存为待处理。有产品 ID 时校验公开可见，保存产品 ID 并记录详情页来源。咨询产品优先保存访客提交的名称。同一号码 60 秒内相同内容仅写入一次。IP 或号码任一维度达到 1 分钟 1 次或 1 小时 5 次即拦截。验证码一次有效，错误或过期时前端需刷新。 提交时须勾选同意隐私说明。

**请求体**（`application/json`）

字段：[SubmitMessage](#submitmessage)

**成功响应（200）**

`data`：[Empty](#empty)

**错误响应**：400、404、409、429、500、503（含义见[错误响应](#错误响应)）。

## 产品分类管理

### 查询后台分类树

`GET /api/admin/catalog/categories/tree`

认证：Bearer Token；权限码：`catalog:category:list`；实现方式：`portal-new`。

返回后台分类树。筛选时保留命中节点的祖先路径。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| keyword | query | string | 否 | 节点名称包含匹配；最长 50 |
| status | query | integer | 否 | 0 启用，1 停用；枚举：`0` / `1`；示例 `0` |

**成功响应（200）**

`data`：[AdminCategory](#admincategory) 数组

**错误响应**：400、401、403、500（含义见[错误响应](#错误响应)）。

### 获取分类详情

`GET /api/admin/catalog/categories/{id}`

认证：Bearer Token；权限码：`catalog:category:query`；实现方式：`portal-new`。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| id | path | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**成功响应（200）**

`data`：[AdminCategory](#admincategory)

**错误响应**：400、401、403、404、500（含义见[错误响应](#错误响应)）。

### 编辑产品分类

`PUT /api/admin/catalog/categories/{id}`

认证：Bearer Token；权限码：`catalog:category:edit`；实现方式：`portal-new`。

切换节点类型须符合现有子节点和挂载产品约束。父节点移动使用 position 接口。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| id | path | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**请求体**（`application/json`）

字段：[CategoryUpdate](#categoryupdate)

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409、500（含义见[错误响应](#错误响应)）。

### 删除产品分类

`DELETE /api/admin/catalog/categories/{id}`

认证：Bearer Token；权限码：`catalog:category:remove`；实现方式：`portal-new`。

管理端二次确认后调用。有子节点或产品时阻止删除，可先移动或删除依赖。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| id | path | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409、500（含义见[错误响应](#错误响应)）。

### 新增产品分类

`POST /api/admin/catalog/categories`

认证：Bearer Token；权限码：`catalog:category:add`；实现方式：`portal-new`。

分类树最多三级，C 节点不能继续添加子节点，同级名称唯一。新建默认启用。

**请求体**（`application/json`）

字段：[CategoryCreate](#categorycreate)

**成功响应（200）**

`data`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| version | integer(int64) | 否 | 读取记录时获得的版本号，用于并发更新校验；示例 `1`；最小 1 |

**错误响应**：400、401、403、409、500（含义见[错误响应](#错误响应)）。

### 启用或停用产品分类

`PUT /api/admin/catalog/categories/{id}/status`

认证：Bearer Token；权限码：`catalog:category:status`；实现方式：`portal-new`。

停用使整条分支从官网隐藏，产品本身的上下架状态保留。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| id | path | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**请求体**（`application/json`）

字段：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| status | integer | 是 | 0 启用，1 停用；枚举：`0` / `1`；示例 `0` |

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409、500（含义见[错误响应](#错误响应)）。

### 移动及重排产品分类

`PUT /api/admin/catalog/categories/{id}/position`

认证：Bearer Token；权限码：`catalog:category:edit`；实现方式：`portal-new`。

orderedIds 为移动后目标父节点下完整的有序同级 ID 列表，须包含当前节点，服务端重排受影响节点。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| id | path | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**请求体**（`application/json`）

字段：[NodePosition](#nodeposition)

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409、500（含义见[错误响应](#错误响应)）。

## 产品管理

### 分页查询后台产品

`GET /api/admin/catalog/products`

认证：Bearer Token；权限码：`catalog:product:list`；实现方式：`portal-new`。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| pageNum | query | integer | 否 | 从 1 开始；默认 `1`；最小 1 |
| pageSize | query | integer | 否 | 每页条数；枚举：`10` / `20` / `50`；默认 `10` |
| name | query | string | 否 | 产品名称包含匹配；最长 100 |
| categoryId | query | string | 否 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| status | query | integer | 否 | 0 草稿，1 已上架，2 已下架；枚举：`0` / `1` / `2`；示例 `1` |
| startDate | query | string(date) | 否 | 按 Asia/Shanghai 业务日期计算，起止日期均包含在内；示例 `2026-11-30` |
| endDate | query | string(date) | 否 | 按 Asia/Shanghai 业务日期计算，起止日期均包含在内；示例 `2026-11-30` |

**成功响应（200）**

分页接口：`data` 为数组，顶层另含 `total`（筛选后总条数）。

`data`：[AdminProductSummary](#adminproductsummary) 数组

**错误响应**：400、401、403、500（含义见[错误响应](#错误响应)）。

### 新建草稿产品

`POST /api/admin/catalog/products`

认证：Bearer Token；权限码：`catalog:product:add`；实现方式：`portal-new`。

新建始终为草稿。主图必须存在，详情图选填。

**请求体**（`application/json`）

字段：[ProductCreate](#productcreate)

**成功响应（200）**

`data`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| version | integer(int64) | 否 | 读取记录时获得的版本号，用于并发更新校验；示例 `1`；最小 1 |

**错误响应**：400、401、403、409、500（含义见[错误响应](#错误响应)）。

### 查询后台产品详情

`GET /api/admin/catalog/products/{id}`

认证：Bearer Token；权限码：`catalog:product:query`；实现方式：`portal-new`。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| id | path | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**成功响应（200）**

`data`：[AdminProduct](#adminproduct)

**错误响应**：400、401、403、404、500（含义见[错误响应](#错误响应)）。

### 编辑产品与图片顺序

`PUT /api/admin/catalog/products/{id}`

认证：Bearer Token；权限码：`catalog:product:edit`；实现方式：`portal-new`。

一次保存产品字段和有序图片。省略 detailAssetIds 时保留当前详情图，传空数组清空。产品状态只能通过 status 接口修改。已上架产品编辑保存后更新官网展示。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| id | path | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**请求体**（`application/json`）

字段：[ProductUpdate](#productupdate)

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409、500（含义见[错误响应](#错误响应)）。

### 删除产品

`DELETE /api/admin/catalog/products/{id}`

认证：Bearer Token；权限码：`catalog:product:remove`；实现方式：`portal-new`。

前端确认后调用，已上架产品须先下架。删除提交后清理失去最后一个有效引用的主图和详情图。仍被草稿、已上架或已下架产品引用的图片继续保留。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| id | path | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409、500（含义见[错误响应](#错误响应)）。

### 产品上架或下架

`PUT /api/admin/catalog/products/{id}/status`

认证：Bearer Token；权限码：`catalog:product:publish`、`catalog:product:unpublish`；实现方式：`portal-new`。

权限随 status 变化，1 要求 publish 权限，2 要求 unpublish 权限。草稿或已下架可以上架，已上架可以下架。记录时间和状态流水，主动刷新官网缓存。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| id | path | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**请求体**（`application/json`）

字段：[ProductStatusUpdate](#productstatusupdate)

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409、500（含义见[错误响应](#错误响应)）。

### 批量删除产品

`POST /api/admin/catalog/products/batch-delete`

认证：Bearer Token；权限码：`catalog:product:remove`；实现方式：`portal-new`。

只处理传入的产品 ID。所有记录通过权限与状态检查后一起提交，再清理该批产品中失去最后一个有效引用的主图和详情图。

**请求体**（`application/json`）

字段：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| ids | array<string> | 是 |  |

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409、500（含义见[错误响应](#错误响应)）。

## 访客管理

### 分页查询访客留言

`GET /api/admin/visitor/messages`

认证：Bearer Token；权限码：`visitor:message:list`；实现方式：`portal-new`。

查询共享留言收件箱。默认按提交时间、ID 倒序，只返回脱敏电话。以电话检索时须有联系方式查看权限。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| pageNum | query | integer | 否 | 从 1 开始；默认 `1`；最小 1 |
| pageSize | query | integer | 否 | 每页条数；枚举：`10` / `20` / `50`；默认 `10` |
| guestName | query | string | 否 | 访客姓名包含匹配；最长 20 |
| phone | query | string | 否 | 按规范化后的完整号码精确查询，需要联系方式查看权限；示例 `021-55550123`；最长 20 |
| productName | query | string | 否 | 咨询产品名称包含匹配；最长 100 |
| status | query | integer | 否 | 0 待处理，1 已处理，2 已忽略；枚举：`0` / `1` / `2`；示例 `0` |
| startDate | query | string(date) | 否 | 按 Asia/Shanghai 业务日期计算，起止日期均包含在内；示例 `2026-11-30` |
| endDate | query | string(date) | 否 | 按 Asia/Shanghai 业务日期计算，起止日期均包含在内；示例 `2026-11-30` |

**成功响应（200）**

分页接口：`data` 为数组，顶层另含 `total`（筛选后总条数）。

`data`：[MessageSummary](#messagesummary) 数组

**错误响应**：400、401、403、500（含义见[错误响应](#错误响应)）。

### 读取留言详情

`GET /api/admin/visitor/messages/{id}`

认证：Bearer Token；权限码：`visitor:message:query`；实现方式：`portal-new`。

按留言查看权限读取详情。完整电话额外要求 visitor:message:contact 并进行审计。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| id | path | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**成功响应（200）**

`data`：[MessageDetail](#messagedetail)

**错误响应**：400、401、403、404、500（含义见[错误响应](#错误响应)）。

### 处理单条留言或更新备注

`PUT /api/admin/visitor/messages/{id}/handling`

认证：Bearer Token；权限码：`visitor:message:handle`；实现方式：`portal-new`。

status 与 handleRemark 至少提供一项。提交处理状态时自动写入处理人和处理时间，访客原文保持只读。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| id | path | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**请求体**（`application/json`）

字段：[HandleMessage](#handlemessage)

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、500（含义见[错误响应](#错误响应)）。

### 批量标记留言处理状态

`POST /api/admin/visitor/messages/batch-handle`

认证：Bearer Token；权限码：`visitor:message:handle`；实现方式：`portal-new`。

items 中每个 ID 仅出现一次。确认留言均存在后在同一个事务中处理。

**请求体**（`application/json`）

字段：[BatchHandleMessage](#batchhandlemessage)

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、500（含义见[错误响应](#错误响应)）。

### 删除选中的访客留言

`POST /api/admin/visitor/messages/batch-delete`

认证：Bearer Token；权限码：`visitor:message:remove`；实现方式：`portal-new`。

前端二次确认后提交勾选 ID，可删除一条或多条。后台列表、详情和导出随即停止提供已删除记录。

**请求体**（`application/json`）

字段：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| ids | array<string> | 是 |  |

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、500（含义见[错误响应](#错误响应)）。

### 按筛选条件导出访客留言

`POST /api/admin/visitor/messages/export`

认证：Bearer Token；权限码：`visitor:message:export`、`visitor:message:contact`；实现方式：`portal-new`。

核对导出和联系方式权限，按列表查询条件导出 XLSX 文件。

**请求体**（`application/json`）

字段：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| guestName | string | 否 | 访客姓名包含匹配；最长 20 |
| phone | string | 否 | 按规范化后的完整号码精确查询，需要联系方式查看权限；示例 `021-55550123`；最长 20 |
| productName | string | 否 | 咨询产品名称包含匹配；最长 100 |
| status | integer | 否 | 0 待处理，1 已处理，2 已忽略；枚举：`0` / `1` / `2`；示例 `0` |
| startDate | string(date) | 否 | 按 Asia/Shanghai 业务日期计算，起止日期均包含在内；示例 `2026-11-30` |
| endDate | string(date) | 否 | 按 Asia/Shanghai 业务日期计算，起止日期均包含在内；示例 `2026-11-30` |

**成功响应（200）**

二进制下载（`application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`），成功时直接返回文件内容。

**错误响应**：400、401、403、500（含义见[错误响应](#错误响应)）。

## 管理会话

### 获取后台登录验证码

`GET /api/admin/captchaImage`

认证：**匿名**；实现方式：`framework-adapted`。

**成功响应（200）**

`data`：[AdminCaptcha](#admincaptcha)

**错误响应**：400、429、500、503（含义见[错误响应](#错误响应)）。

### 内部用户登录

`POST /api/admin/login`

认证：**匿名**；实现方式：`framework-adapted`。

返回 data.token。验证码开关由 captchaImage 返回。管理员重置密码后仅开放必要会话和改密入口。

**请求体**（`application/json`）

字段：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| username | string | 是 | 登录账号，创建后不可修改；示例 `operator01`；最长 30 |
| password | string(password) | 是 | 当前密码；最长 20 |
| uuid | string | 否 | 后台验证码挑战 ID。验证码开启时必填；最长 100 |
| code | string | 否 | 后台验证码答案。验证码开启时必填；最长 16 |

**成功响应（200）**

`data`：[LoginResult](#loginresult)

**错误响应**：400、401、429、500（含义见[错误响应](#错误响应)）。

### 退出管理端

`POST /api/admin/logout`

认证：Bearer Token；实现方式：`framework-adapted`。

撤销当前会话令牌。

**成功响应（200）**

`data`：[Empty](#empty)

**错误响应**：400、401、403、500（含义见[错误响应](#错误响应)）。

### 获取当前用户和权限

`GET /api/admin/getInfo`

认证：Bearer Token；实现方式：`framework-adapted`。

返回当前账号、角色、按钮权限和强制改密状态。

**成功响应（200）**

`data`：[CurrentUser](#currentuser)

**错误响应**：400、401、403、500（含义见[错误响应](#错误响应)）。

### 获取当前用户管理端路由

`GET /api/admin/getRouters`

认证：Bearer Token；实现方式：`framework-adapted`。

根据当前角色和菜单状态生成可访问的后台路由。

**成功响应（200）**

`data`：[MenuRoute](#menuroute) 数组

**错误响应**：400、401、403、500（含义见[错误响应](#错误响应)）。

### 修改当前用户密码

`PUT /api/admin/system/user/profile/updatePwd`

认证：Bearer Token；实现方式：`framework-adapted`。

改密后撤销旧会话。前端清空 token 并重新登录。支持被管理员重置密码后的强制改密。

**请求体**（`application/json`）

字段：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| oldPassword | string(password) | 是 | 现有密码；最长 20 |
| newPassword | string(password) | 是 | 8–20 位，包含大小写字母、数字、特殊符号四类中的至少三类；最长 20，最短 8 |

**成功响应（200）**

`data`：[Empty](#empty)

**错误响应**：400、401、403、409、500（含义见[错误响应](#错误响应)）。

## 后台用户

### 分页查询后台用户

`GET /api/admin/system/user/list`

认证：Bearer Token；权限码：`system:user:list`；实现方式：`framework-adapted`。

部门条件包含下级部门。可按角色筛选关联用户。仅返回数据范围内的用户。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| pageNum | query | integer | 否 | 从 1 开始；默认 `1`；最小 1 |
| pageSize | query | integer | 否 | 每页条数；枚举：`10` / `20` / `50`；默认 `10` |
| userName | query | string | 否 | 账号包含匹配；最长 30 |
| nickName | query | string | 否 | 姓名包含匹配；最长 30 |
| phonenumber | query | string | 否 | 手机号包含匹配；最长 11 |
| deptId | query | string | 否 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| roleId | query | string | 否 | 关联角色 ID（十进制 BIGINT 字符串）；示例 `2`；最长 19 |
| status | query | integer | 否 | 0 启用，1 停用；枚举：`0` / `1`；示例 `0` |
| startDate | query | string(date) | 否 | 按 Asia/Shanghai 业务日期计算，起止日期均包含在内；示例 `2026-11-30` |
| endDate | query | string(date) | 否 | 按 Asia/Shanghai 业务日期计算，起止日期均包含在内；示例 `2026-11-30` |

**成功响应（200）**

分页接口：`data` 为数组，顶层另含 `total`（筛选后总条数）。

`data`：[UserDto](#userdto) 数组

**错误响应**：400、401、403、500（含义见[错误响应](#错误响应)）。

### 查询后台用户详情

`GET /api/admin/system/user/{userId}`

认证：Bearer Token；权限码：`system:user:query`；实现方式：`framework-adapted`。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| userId | path | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**成功响应（200）**

`data`：[UserDto](#userdto)

**错误响应**：400、401、403、404、500（含义见[错误响应](#错误响应)）。

### 删除后台用户

`DELETE /api/admin/system/user/{userId}`

认证：Bearer Token；权限码：`system:user:remove`；实现方式：`framework-adapted`。

同一路径可传单 ID 或逗号分隔的多个 ID。前端二次确认。保护超级管理员和当前账号，逻辑删除后账号名仍占用。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| userId | path | string | 是 | 一个或多个逗号分隔的十进制 ID；示例 `1001,1002` |

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409、500（含义见[错误响应](#错误响应)）。

### 新增后台用户

`POST /api/admin/system/user`

认证：Bearer Token；权限码：`system:user:add`；实现方式：`framework-adapted`。

账号创建后不可改名，逻辑删除后名称仍占用。至少绑定一个启用角色。

**请求体**（`application/json`）

字段：[UserCreate](#usercreate)

**成功响应（200）**

`data`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| version | integer(int64) | 否 | 读取记录时获得的版本号，用于并发更新校验；示例 `1`；最小 1 |

**错误响应**：400、401、403、409、500（含义见[错误响应](#错误响应)）。

### 编辑后台用户

`PUT /api/admin/system/user`

认证：Bearer Token；权限码：`system:user:edit`；实现方式：`framework-adapted`。

只编辑基本信息和角色。密码使用重置或个人改密接口修改。

**请求体**（`application/json`）

字段：[UserUpdate](#userupdate)

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409、500（含义见[错误响应](#错误响应)）。

### 启用或停用后台用户

`PUT /api/admin/system/user/changeStatus`

认证：Bearer Token；权限码：`system:user:edit`；实现方式：`framework-adapted`。

停用后，已有会话在下一次请求时返回 401。保护超级管理员和当前账号。

**请求体**（`application/json`）

字段：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| userId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| status | integer | 是 | 0 启用，1 停用；枚举：`0` / `1`；示例 `0` |

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409、500（含义见[错误响应](#错误响应)）。

### 批量停用后台用户

`POST /api/admin/system/user/batch-disable`

认证：Bearer Token；权限码：`system:user:edit`；实现方式：`portal-extension`。

批量操作检查全部用户权限及保护规则后提交。

**请求体**（`application/json`）

字段：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| ids | array<string> | 是 |  |

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409、500（含义见[错误响应](#错误响应)）。

### 重置后台用户密码

`PUT /api/admin/system/user/resetPwd`

认证：Bearer Token；权限码：`system:user:resetPwd`；实现方式：`framework-adapted`。

二次确认后将账号重置为系统配置的初始凭证，并撤销已有会话。接口响应不返回明文密码，用户下次登录须改密。

**请求体**（`application/json`）

字段：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| userId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409、500（含义见[错误响应](#错误响应)）。

### 查询用户角色绑定

`GET /api/admin/system/user/authRole/{userId}`

认证：Bearer Token；权限码：`system:user:query`；实现方式：`framework-adapted`。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| userId | path | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**成功响应（200）**

`data`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| userId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| roleIds | array<string> | 是 |  |
| roles | array<object> | 是 |  |
| roles[].roleId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| roles[].roleName | string | 是 | 角色名称；示例 `内容编辑`；最长 30，最短 2 |
| roles[].status | integer | 是 | 0 启用，1 停用；枚举：`0` / `1`；示例 `0` |

**错误响应**：400、401、403、404、500（含义见[错误响应](#错误响应)）。

### 分配后台用户角色

`PUT /api/admin/system/user/authRole`

认证：Bearer Token；权限码：`system:user:edit`；实现方式：`framework-adapted`。

替换账号绑定的启用角色。有效权限在下一次请求生效。

**请求体**（`application/json`）

字段：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| userId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| roleIds | array<string> | 是 |  |

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409、500（含义见[错误响应](#错误响应)）。

### 下载用户导入模板

`POST /api/admin/system/user/importTemplate`

认证：Bearer Token；权限码：`system:user:import`；实现方式：`framework-adapted`。

**成功响应（200）**

二进制下载（`application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`），成功时直接返回文件内容。

**错误响应**：400、401、403、500（含义见[错误响应](#错误响应)）。

### 按模板导入后台用户

`POST /api/admin/system/user/importData`

认证：Bearer Token；权限码：`system:user:import`；实现方式：`framework-adapted`。

导入 XLSX，逐行返回处理结果。逻辑删除的账号名仍占用，受保护账号和非法部门、角色均按规则拒绝。

**请求体**（`multipart/form-data`）

字段：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| file | string(binary) | 是 | 文件内容 |
| updateSupport | boolean | 否 | 存在同名有效账号时是否允许更新；默认 `False` |

**成功响应（200）**

`data`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| inserted | integer | 是 | 新增数 |
| updated | integer | 是 | 更新数 |
| failed | integer | 是 | 失败数 |
| errors | array<object> | 是 |  |
| errors[].row | integer | 是 | 模板行号 |
| errors[].message | string | 是 | 失败说明 |

**错误响应**：400、401、403、413、415、500（含义见[错误响应](#错误响应)）。

### 按条件导出后台用户

`POST /api/admin/system/user/export`

认证：Bearer Token；权限码：`system:user:export`；实现方式：`framework-adapted`。

按当前筛选及数据范围导出，不包含密码、会话或重置状态凭证。

**请求体**（`application/json`）

字段：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| userName | string | 否 | 账号包含匹配；最长 30 |
| nickName | string | 否 | 姓名包含匹配；最长 30 |
| phonenumber | string | 否 | 手机号包含匹配；最长 11 |
| deptId | string | 否 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| roleId | string | 否 | 按关联角色筛选（十进制 BIGINT 字符串）；示例 `2`；最长 19 |
| status | integer | 否 | 0 启用，1 停用；枚举：`0` / `1`；示例 `0` |
| startDate | string(date) | 否 | 按 Asia/Shanghai 业务日期计算，起止日期均包含在内；示例 `2026-11-30` |
| endDate | string(date) | 否 | 按 Asia/Shanghai 业务日期计算，起止日期均包含在内；示例 `2026-11-30` |

**成功响应（200）**

二进制下载（`application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`），成功时直接返回文件内容。

**错误响应**：400、401、403、500（含义见[错误响应](#错误响应)）。

## 后台角色

### 分页查询角色

`GET /api/admin/system/role/list`

认证：Bearer Token；权限码：`system:role:list`；实现方式：`framework-adapted`。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| pageNum | query | integer | 否 | 从 1 开始；默认 `1`；最小 1 |
| pageSize | query | integer | 否 | 每页条数；枚举：`10` / `20` / `50`；默认 `10` |
| roleName | query | string | 否 | 角色名称包含匹配；最长 30 |
| roleKey | query | string | 否 | 权限字符包含匹配；最长 50 |
| status | query | integer | 否 | 0 启用，1 停用；枚举：`0` / `1`；示例 `0` |
| startDate | query | string(date) | 否 | 按 Asia/Shanghai 业务日期计算，起止日期均包含在内；示例 `2026-11-30` |
| endDate | query | string(date) | 否 | 按 Asia/Shanghai 业务日期计算，起止日期均包含在内；示例 `2026-11-30` |

**成功响应（200）**

分页接口：`data` 为数组，顶层另含 `total`（筛选后总条数）。

`data`：[RoleDto](#roledto) 数组

**错误响应**：400、401、403、500（含义见[错误响应](#错误响应)）。

### 查询角色详情

`GET /api/admin/system/role/{roleId}`

认证：Bearer Token；权限码：`system:role:query`；实现方式：`framework-adapted`。

查询角色详情及关联用户数量。具有用户列表权限时，通过 listAdminUsers 的 roleId 条件分页查看数据范围内的关联用户。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| roleId | path | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**成功响应（200）**

`data`：[RoleDto](#roledto)

**错误响应**：400、401、403、404、500（含义见[错误响应](#错误响应)）。

### 删除角色

`DELETE /api/admin/system/role/{roleId}`

认证：Bearer Token；权限码：`system:role:remove`；实现方式：`framework-adapted`。

单个或逗号分隔多个角色 ID。已有用户绑定的角色须先解绑，内置角色不可删除。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| roleId | path | string | 是 | 一个或多个逗号分隔的十进制 ID；示例 `1001,1002` |

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409、500（含义见[错误响应](#错误响应)）。

### 新增角色

`POST /api/admin/system/role`

认证：Bearer Token；权限码：`system:role:add`；实现方式：`framework-adapted`。

角色名称和权限字符唯一。可同步设置功能权限与数据范围。

**请求体**（`application/json`）

字段：[RoleCreate](#rolecreate)

**成功响应（200）**

`data`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| version | integer(int64) | 否 | 读取记录时获得的版本号，用于并发更新校验；示例 `1`；最小 1 |

**错误响应**：400、401、403、409、500（含义见[错误响应](#错误响应)）。

### 编辑角色

`PUT /api/admin/system/role`

认证：Bearer Token；权限码：`system:role:edit`；实现方式：`framework-adapted`。

使用菜单节点 ID 保存功能授权，受影响用户下一次请求生效，内置角色受保护。

**请求体**（`application/json`）

字段：[RoleUpdate](#roleupdate)

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409、500（含义见[错误响应](#错误响应)）。

### 启用或停用角色

`PUT /api/admin/system/role/changeStatus`

认证：Bearer Token；权限码：`system:role:edit`；实现方式：`framework-adapted`。

停用角色贡献的功能权限及数据范围在下一次请求失效。

**请求体**（`application/json`）

字段：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| roleId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| status | integer | 是 | 0 启用，1 停用；枚举：`0` / `1`；示例 `0` |

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409、500（含义见[错误响应](#错误响应)）。

### 设置角色数据范围

`PUT /api/admin/system/role/dataScope`

认证：Bearer Token；权限码：`system:role:edit`；实现方式：`framework-adapted`。

自定义部门范围需提交 deptIds。其余范围不使用该字段。

**请求体**（`application/json`）

字段：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| roleId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| dataScope | integer | 是 | 1 全部，2 自定义部门，3 本部门，4 本部门及以下，5 仅本人；枚举：`1` / `2` / `3` / `4` / `5`；示例 `1` |
| deptIds | array<string> | 否 |  |

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409、500（含义见[错误响应](#错误响应)）。

### 获取角色部门范围选项

`GET /api/admin/system/role/deptTree/{roleId}`

认证：Bearer Token；权限码：`system:role:query`；实现方式：`framework-adapted`。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| roleId | path | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**成功响应（200）**

`data`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| checkedKeys | array<string> | 是 |  |
| depts | array<[SelectNode](#selectnode)> | 是 |  |

**错误响应**：400、401、403、404、500（含义见[错误响应](#错误响应)）。

### 获取角色可授权菜单树及勾选项

`GET /api/admin/system/menu/roleMenuTreeselect/{roleId}`

认证：Bearer Token；权限码：`system:role:query`；实现方式：`framework-adapted`。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| roleId | path | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**成功响应（200）**

`data`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| checkedKeys | array<string> | 是 |  |
| menus | array<[SelectNode](#selectnode)> | 是 |  |

**错误响应**：400、401、403、404、500（含义见[错误响应](#错误响应)）。

### 查询可分配的启用角色

`GET /api/admin/system/role/optionselect`

认证：Bearer Token；权限码：`system:role:query`；实现方式：`framework-adapted`。

**成功响应（200）**

`data`：对象数组

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| [].roleId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| [].roleName | string | 是 | 角色名称；示例 `内容编辑`；最长 30，最短 2 |

**错误响应**：400、401、403、500（含义见[错误响应](#错误响应)）。

## 后台菜单

### 查询后台菜单节点

`GET /api/admin/system/menu/list`

认证：Bearer Token；权限码：`system:menu:list`；实现方式：`framework-adapted`。

返回扁平节点列表，由前端按 parentId 构造菜单树。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| menuName | query | string | 否 | 菜单名称包含匹配；最长 50 |
| status | query | integer | 否 | 0 启用，1 停用；枚举：`0` / `1`；示例 `0` |

**成功响应（200）**

`data`：[MenuDto](#menudto) 数组

**错误响应**：400、401、403、500（含义见[错误响应](#错误响应)）。

### 查询后台菜单详情

`GET /api/admin/system/menu/{menuId}`

认证：Bearer Token；权限码：`system:menu:query`；实现方式：`framework-adapted`。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| menuId | path | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**成功响应（200）**

`data`：[MenuDto](#menudto)

**错误响应**：400、401、403、404、500（含义见[错误响应](#错误响应)）。

### 删除后台菜单

`DELETE /api/admin/system/menu/{menuId}`

认证：Bearer Token；权限码：`system:menu:remove`；实现方式：`framework-adapted`。

二次确认后删除，无有效子节点时才允许删除。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| menuId | path | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409、500（含义见[错误响应](#错误响应)）。

### 新增后台菜单

`POST /api/admin/system/menu`

认证：Bearer Token；权限码：`system:menu:add`；实现方式：`framework-adapted`。

目录和页面必须填路由，页面必须填组件路径，按钮必须填唯一权限标识。同级菜单名称唯一。新权限标识使用模块:资源:操作格式，非内置管理员仅可设置其当前持有的权限标识。

**请求体**（`application/json`）

字段：[MenuCreate](#menucreate)

**成功响应（200）**

`data`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| version | integer(int64) | 否 | 读取记录时获得的版本号，用于并发更新校验；示例 `1`；最小 1 |

**错误响应**：400、401、403、409、500（含义见[错误响应](#错误响应)）。

### 编辑后台菜单

`PUT /api/admin/system/menu`

认证：Bearer Token；权限码：`system:menu:edit`；实现方式：`framework-adapted`。

隐藏只影响菜单呈现，停用会撤销访问权限。移动校验父子类型和循环关系。变更后的权限标识使用模块:资源:操作格式，非内置管理员仅可设置其当前持有的权限标识。

**请求体**（`application/json`）

字段：[MenuUpdate](#menuupdate)

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409、500（含义见[错误响应](#错误响应)）。

### 查询后台菜单树选项

`GET /api/admin/system/menu/treeselect`

认证：Bearer Token；权限码：`system:menu:list`；实现方式：`framework-adapted`。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| assignable | query | boolean | 否 | 默认 `False` |

**成功响应（200）**

`data`：[SelectNode](#selectnode) 数组

**错误响应**：400、401、403、500（含义见[错误响应](#错误响应)）。

### 移动及重排后台菜单

`PUT /api/admin/system/menu/{menuId}/position`

认证：Bearer Token；权限码：`system:menu:edit`；实现方式：`portal-extension`。

orderedIds 为移动后目标父节点下完整的有序同级 ID，须包含当前节点。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| menuId | path | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |

**请求体**（`application/json`）

字段：[NodePosition](#nodeposition)

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409、500（含义见[错误响应](#错误响应)）。

## 部门与字典

### 获取用户管理部门树

`GET /api/admin/system/user/deptTree`

认证：Bearer Token；权限码：`system:user:list`；实现方式：`framework-adapted`。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| deptName | query | string | 否 | 部门名称；示例 `销售部`；最长 30 |
| status | query | integer | 否 | 0 启用，1 停用；枚举：`0` / `1`；示例 `0` |

**成功响应（200）**

`data`：[SelectNode](#selectnode) 数组

**错误响应**：400、401、403、500（含义见[错误响应](#错误响应)）。

### 按类型查询管理端字典

`GET /api/admin/system/dict/data/type/{dictType}`

认证：Bearer Token；实现方式：`framework-adapted`。

字典的 dictValue 为字符串，数字枚举字段按目标 DTO 转换。产品和留言状态可由此显示。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| dictType | path | string | 是 | 字典类型标识；示例 `portal_product_status`；最长 100 |

**成功响应（200）**

`data`：对象数组

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| [].dictLabel | string | 是 | 字典文本 |
| [].dictValue | string | 是 | 字典值，按字符串返回 |
| [].dictSort | integer | 否 | 数值越小越靠前；示例 `0`；最小 0 |
| [].listClass | string | 否 | 状态样式标识 |

**错误响应**：400、401、403、500（含义见[错误响应](#错误响应)）。

### 查询部门管理树

`GET /api/admin/system/dept/tree`

认证：Bearer Token。

需 system:dept:list 权限。包含启用和停用部门。

**成功响应（200）**

`data`：[DeptManagementNode](#deptmanagementnode) 数组

**错误响应**：401、403（含义见[错误响应](#错误响应)）。

### 新增部门

`POST /api/admin/system/dept`

认证：Bearer Token。

需 system:dept:add 权限。新部门默认启用，同一上级下部门名称须唯一。

**请求体**（`application/json`）

字段：[DeptManagementSave](#deptmanagementsave)

**成功响应（200）**

`data`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | string | 是 |  |

**错误响应**：400、401、403、404、409（含义见[错误响应](#错误响应)）。

### 编辑部门

`PUT /api/admin/system/dept/{deptId}`

认证：Bearer Token。

需 system:dept:edit 权限。可调整上级和排序，移动时同步更新下属部门的祖先路径。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| deptId | path | string | 是 |  |

**请求体**（`application/json`）

字段：[DeptManagementSave](#deptmanagementsave)

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409（含义见[错误响应](#错误响应)）。

### 启用或停用部门

`PUT /api/admin/system/dept/{deptId}/status`

认证：Bearer Token。

需 system:dept:edit 权限。停用前检查启用下级、用户归属、角色授权和留言接收配置。

**请求参数**

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| deptId | path | string | 是 |  |

**请求体**（`application/json`）

字段：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| status | integer | 是 | 0 启用，1 停用；枚举：`0` / `1` |

**成功响应（200）**

`data`：[Affected](#affected)

**错误响应**：400、401、403、404、409（含义见[错误响应](#错误响应)）。

## 数据结构

请求体与响应 `data` 引用的结构定义如下。嵌套对象以 `父字段.子字段` 表示，数组以 `字段[].子字段` 表示。

### Empty

类型：object

### Affected

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| affected | integer | 是 | 受影响记录数；示例 `1`；最小 0 |

### ApiError

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| code | integer | 是 | 与 HTTP 状态码一致 |
| msg | string | 是 | 可展示给用户的错误信息 |
| data | object | 是 |  |
| data.reason | string | 是 | 业务错误标识 |
| data.fields | map<string, string> | 否 | 字段级校验提示，键为请求字段名。 |
| data.currentVersion | integer(int64) | 否 | 读取记录时获得的版本号，用于并发更新校验；示例 `1`；最小 1 |
| data.childCount | integer | 否 | 关联子节点数量 |
| data.productCount | integer | 否 | 关联产品数量 |

### PublicCategory

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| name | string | 是 | 分类名称；示例 `压力仪表`；最长 50，最短 1 |
| nodeType | string | 是 | M 目录，C 末级分类；枚举：`M` / `C`；示例 `C` |
| icon | string | 否 | 图标标识；最长 100 |
| coverUrl | string | 否 | HTTPS 地址或同源相对路径；示例 `https://cdn.example.com/instruments/1001.png` |
| children | array<[PublicCategory](#publiccategory)> | 是 |  |

### PublicProductCard

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| categoryId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| name | string | 是 | 产品名称；示例 `压力变送器`；最长 100，最短 2 |
| subTitle | string | 否 | 产品说明（副标题）；示例 `适用于工业现场压力测量`；最长 200 |
| mainImageUrl | string | 是 | HTTPS 地址或同源相对路径；示例 `https://cdn.example.com/instruments/1001.png` |

### PublicProductDetail

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| categoryId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| name | string | 是 | 产品名称；示例 `压力变送器`；最长 100，最短 2 |
| subTitle | string | 否 | 产品说明（副标题）；示例 `适用于工业现场压力测量`；最长 200 |
| mainImageUrl | string | 是 | HTTPS 地址或同源相对路径；示例 `https://cdn.example.com/instruments/1001.png` |
| categoryPath | array<object> | 是 |  |
| categoryPath[].id | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| categoryPath[].name | string | 是 | 分类名称；示例 `压力仪表`；最长 50，最短 1 |
| detailImageUrls | array<string> | 是 |  |
| relatedProducts | array<[PublicProductCard](#publicproductcard)> | 是 |  |

### HomeProductGroup

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| categoryId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| categoryName | string | 是 | 分类名称；示例 `压力仪表`；最长 50，最短 1 |
| products | array<[PublicProductCard](#publicproductcard)> | 是 |  |

### PublicCaptcha

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| captchaId | string | 是 | 一次性验证码挑战 ID；示例 `captcha-demo-1001`；最长 100 |
| imageDataUrl | string | 是 | 可直接绑定至图片 src 的 data URL；示例 `data:image/png;base64,AA==` |
| expiresIn | integer | 是 | 验证码剩余有效秒数；示例 `120`；最小 1 |

### SubmitMessage

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| guestName | string | 是 | 访客姓名，支持中英文；示例 `李明`；最长 20，最短 2 |
| phone | string | 是 | 手机号或座机，服务端统一规范化；示例 `021-55550123`；最长 20 |
| company | string | 否 | 公司名称；示例 `示例仪表工程有限公司`；最长 50 |
| productId | string | 否 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| productName | string | 否 | 咨询产品名，可手填或编辑预填值。带产品 ID 且省略名称时使用目录名称，提交空字符串时清空。；示例 `压力变送器`；最长 100 |
| content | string | 是 | 留言内容，须包含有效文字；示例 `请提供这款压力变送器的选型资料和报价。`；最长 500，最短 10 |
| captchaId | string | 是 | 一次性验证码挑战 ID；示例 `captcha-demo-1001`；最长 100 |
| captchaCode | string | 是 | 图形验证码答案；示例 `7`；最长 16，最短 1 |
| privacyAccepted | boolean | 是 | 访客是否同意隐私说明；枚举：`True`；示例 `True` |

### CategoryCreate

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| parentId | string | 是 | 父节点 ID。0 表示根。；示例 `0`；最长 19 |
| name | string | 是 | 分类名称；示例 `压力仪表`；最长 50，最短 1 |
| nodeType | string | 是 | M 目录，C 末级分类；枚举：`M` / `C`；示例 `C` |
| orderNum | integer | 否 | 数值越小越靠前；示例 `0`；最小 0 |
| icon | string | 否 | 图标标识；最长 100 |
| coverAssetId | string | 否 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| remark | string | 否 | 后台备注；最长 200 |

### CategoryUpdate

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| name | string | 是 | 分类名称；示例 `压力仪表`；最长 50，最短 1 |
| nodeType | string | 是 | M 目录，C 末级分类；枚举：`M` / `C`；示例 `C` |
| orderNum | integer | 否 | 数值越小越靠前；示例 `0`；最小 0 |
| icon | string | 否 | 图标标识；最长 100 |
| coverAssetId | string | 否 | 传 null 清除封面；示例 `1001`；最长 19 |
| remark | string | 否 | 后台备注；最长 200 |

### AdminCategory

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| parentId | string | 是 | 父节点 ID。0 表示根。；示例 `0`；最长 19 |
| name | string | 是 | 分类名称；示例 `压力仪表`；最长 50，最短 1 |
| nodeType | string | 是 | M 目录，C 末级分类；枚举：`M` / `C`；示例 `C` |
| orderNum | integer | 是 | 数值越小越靠前；示例 `0`；最小 0 |
| icon | string | 否 | 图标标识；最长 100 |
| coverAssetId | string | 否 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| remark | string | 否 | 后台备注；最长 200 |
| id | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| status | integer | 是 | 0 启用，1 停用；枚举：`0` / `1`；示例 `0` |
| coverUrl | string | 否 | HTTPS 地址或同源相对路径；示例 `https://cdn.example.com/instruments/1001.png` |
| createTime | string(date-time) | 否 | ISO 8601 时间，包含时区偏移；示例 `2026-11-30T10:00:00+08:00` |
| updateTime | string(date-time) | 否 | ISO 8601 时间，包含时区偏移；示例 `2026-11-30T10:00:00+08:00` |
| children | array<[AdminCategory](#admincategory)> | 是 |  |

### NodePosition

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| targetParentId | string | 是 | 父节点 ID。0 表示根。；示例 `0`；最长 19 |
| orderedIds | array<string> | 是 |  |

### ProductCreate

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| categoryId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| name | string | 是 | 产品名称；示例 `压力变送器`；最长 100，最短 2 |
| subTitle | string | 否 | 产品说明（副标题）；示例 `适用于工业现场压力测量`；最长 200 |
| mainAssetId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| detailAssetIds | array<string> | 否 | 资源 ID 按展示顺序提交，空数组表示移除全部详情图 |
| sortNum | integer | 否 | 数值越小越靠前；示例 `0`；最小 0 |
| remark | string | 否 | 后台备注；最长 200 |
| confirmDuplicateName | boolean | 否 | 同一分类同名后按后台提示确认保存 |

### ProductUpdate

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| categoryId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| name | string | 是 | 产品名称；示例 `压力变送器`；最长 100，最短 2 |
| subTitle | string | 否 | 产品说明（副标题）；示例 `适用于工业现场压力测量`；最长 200 |
| mainAssetId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| detailAssetIds | array<string> | 否 | 资源 ID 按展示顺序提交，空数组表示移除全部详情图 |
| sortNum | integer | 否 | 数值越小越靠前；示例 `0`；最小 0 |
| remark | string | 否 | 后台备注；最长 200 |
| confirmDuplicateName | boolean | 否 | 同一分类同名后按后台提示确认保存 |
| version | integer(int64) | 是 | 读取记录时获得的版本号，用于并发更新校验；示例 `1`；最小 1 |

### AdminProductSummary

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| categoryId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| name | string | 是 | 产品名称；示例 `压力变送器`；最长 100，最短 2 |
| subTitle | string | 否 | 产品说明（副标题）；示例 `适用于工业现场压力测量`；最长 200 |
| mainImageUrl | string | 否 | HTTPS 地址或同源相对路径；示例 `https://cdn.example.com/instruments/1001.png` |
| status | integer | 是 | 0 草稿，1 已上架，2 已下架；枚举：`0` / `1` / `2`；示例 `1` |
| version | integer(int64) | 是 | 读取记录时获得的版本号，用于并发更新校验；示例 `1`；最小 1 |
| categoryPath | array<object> | 否 |  |
| categoryPath[].id | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| categoryPath[].name | string | 是 | 分类名称；示例 `压力仪表`；最长 50，最短 1 |
| detailImageCount | integer | 否 | 详情图片数量；最大 20，最小 0 |
| sortNum | integer | 否 | 数值越小越靠前；示例 `0`；最小 0 |
| publishedAt | string(date-time) | 否 | ISO 8601 时间，包含时区偏移；示例 `2026-11-30T10:00:00+08:00` |
| unpublishedAt | string(date-time) | 否 | ISO 8601 时间，包含时区偏移；示例 `2026-11-30T10:00:00+08:00` |
| createTime | string(date-time) | 否 | ISO 8601 时间，包含时区偏移；示例 `2026-11-30T10:00:00+08:00` |
| updateTime | string(date-time) | 否 | ISO 8601 时间，包含时区偏移；示例 `2026-11-30T10:00:00+08:00` |

### AdminProduct

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| categoryId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| name | string | 是 | 产品名称；示例 `压力变送器`；最长 100，最短 2 |
| subTitle | string | 否 | 产品说明（副标题）；示例 `适用于工业现场压力测量`；最长 200 |
| mainImageUrl | string | 否 | HTTPS 地址或同源相对路径；示例 `https://cdn.example.com/instruments/1001.png` |
| status | integer | 是 | 0 草稿，1 已上架，2 已下架；枚举：`0` / `1` / `2`；示例 `1` |
| version | integer(int64) | 是 | 读取记录时获得的版本号，用于并发更新校验；示例 `1`；最小 1 |
| categoryPath | array<object> | 否 |  |
| categoryPath[].id | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| categoryPath[].name | string | 是 | 分类名称；示例 `压力仪表`；最长 50，最短 1 |
| detailImageCount | integer | 否 | 详情图片数量；最大 20，最小 0 |
| sortNum | integer | 否 | 数值越小越靠前；示例 `0`；最小 0 |
| publishedAt | string(date-time) | 否 | ISO 8601 时间，包含时区偏移；示例 `2026-11-30T10:00:00+08:00` |
| unpublishedAt | string(date-time) | 否 | ISO 8601 时间，包含时区偏移；示例 `2026-11-30T10:00:00+08:00` |
| createTime | string(date-time) | 否 | ISO 8601 时间，包含时区偏移；示例 `2026-11-30T10:00:00+08:00` |
| updateTime | string(date-time) | 否 | ISO 8601 时间，包含时区偏移；示例 `2026-11-30T10:00:00+08:00` |
| mainAssetId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| detailAssetIds | array<string> | 是 | 资源 ID 按展示顺序提交，空数组表示移除全部详情图 |
| detailImageUrls | array<string> | 否 |  |
| remark | string | 否 | 后台备注；最长 200 |

### ProductStatusUpdate

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| status | integer | 是 | 1 上架，2 下架；枚举：`1` / `2`；示例 `1` |
| version | integer(int64) | 是 | 读取记录时获得的版本号，用于并发更新校验；示例 `1`；最小 1 |

### MessageSummary

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| guestName | string | 是 | 访客姓名，支持中英文；示例 `李明`；最长 20，最短 2 |
| maskedPhone | string | 是 | 脱敏号码；示例 `138****1234`；最长 24 |
| company | string | 否 | 公司名称；示例 `示例仪表工程有限公司`；最长 50 |
| productId | string | 否 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| productName | string | 否 | 咨询产品名，可手填或编辑预填值。带产品 ID 且省略名称时使用目录名称，提交空字符串时清空。；示例 `压力变送器`；最长 100 |
| contentSummary | string | 否 | 留言摘要；最长 100 |
| status | integer | 是 | 0 待处理，1 已处理，2 已忽略；枚举：`0` / `1` / `2`；示例 `0` |
| createTime | string(date-time) | 是 | ISO 8601 时间，包含时区偏移；示例 `2026-11-30T10:00:00+08:00` |

### MessageDetail

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| guestName | string | 是 | 访客姓名，支持中英文；示例 `李明`；最长 20，最短 2 |
| maskedPhone | string | 是 | 脱敏号码；示例 `138****1234`；最长 24 |
| company | string | 否 | 公司名称；示例 `示例仪表工程有限公司`；最长 50 |
| productId | string | 否 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| productName | string | 否 | 咨询产品名，可手填或编辑预填值。带产品 ID 且省略名称时使用目录名称，提交空字符串时清空。；示例 `压力变送器`；最长 100 |
| contentSummary | string | 否 | 留言摘要；最长 100 |
| status | integer | 是 | 0 待处理，1 已处理，2 已忽略；枚举：`0` / `1` / `2`；示例 `0` |
| createTime | string(date-time) | 是 | ISO 8601 时间，包含时区偏移；示例 `2026-11-30T10:00:00+08:00` |
| phone | string | 否 | 完整联系电话，仅用户同时拥有明文查看权限时返回；示例 `021-55550123`；最长 20 |
| content | string | 是 | 留言内容，须包含有效文字；示例 `请提供这款压力变送器的选型资料和报价。`；最长 500，最短 10 |
| sourceType | string | 是 | 留言来源；枚举：`CONTACT` / `PRODUCT_DETAIL` |
| sourcePage | string | 是 | 服务端记录的官网来源路径；示例 `/contact`；最长 200 |
| submitIp | string | 否 | 提交 IP，仅授权人员可见；最长 50 |
| handleRemark | string | 否 | 后台备注；最长 200 |
| handleBy | string | 否 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| handleByName | string | 否 | 处理人姓名；最长 30 |
| handleTime | string(date-time) | 否 | ISO 8601 时间，包含时区偏移；示例 `2026-11-30T10:00:00+08:00` |

### HandleMessage

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| status | integer | 否 | 已处理或已忽略，省略表示仅更新处理备注；枚举：`1` / `2`；示例 `1` |
| handleRemark | string | 否 | 后台备注；最长 200 |

### BatchHandleMessage

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| items | array<object> | 是 |  |
| items[].id | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| status | integer | 是 | 1 已处理，2 已忽略；枚举：`1` / `2`；示例 `1` |
| handleRemark | string | 否 | 后台备注；最长 200 |

### AdminCaptcha

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| captchaEnabled | boolean | 是 | 是否开启登录图形验证码 |
| uuid | string | 否 | 挑战 ID，启用验证码时返回；最长 100 |
| img | string | 否 | 后台验证码图片的 Base64 内容，前端添加 data URL 前缀；示例 `AA==` |

### LoginResult

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| token | string | 是 | 用于 Bearer 认证的会话令牌 |
| mustChangePassword | boolean | 是 | 是否需先修改密码 |

### CurrentUser

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| user | object | 是 |  |
| user.userId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| user.userName | string | 是 | 登录账号，创建后不可修改；示例 `operator01`；最长 30 |
| user.nickName | string | 是 | 用户姓名；示例 `运营人员`；最长 30，最短 2 |
| user.deptId | string | 否 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| user.avatar | string | 否 | HTTPS 地址或同源相对路径；示例 `https://cdn.example.com/instruments/1001.png` |
| roles | array<string> | 是 |  |
| permissions | array<string> | 是 |  |
| mustChangePassword | boolean | 是 | 是否需先修改密码 |

### MenuRoute

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| name | string | 是 | 路由名称 |
| path | string | 是 | 路由路径 |
| hidden | boolean | 否 | 是否在侧栏隐藏 |
| redirect | string | 否 | 重定向地址 |
| component | string | 否 | 前端组件标识 |
| alwaysShow | boolean | 否 | 是否始终显示父菜单 |
| meta | object | 否 |  |
| meta.title | string | 否 | 菜单名称；示例 `产品管理`；最长 50，最短 1 |
| meta.icon | string | 否 | 图标 |
| meta.noCache | boolean | 否 | 是否禁用缓存 |
| meta.link | string | 否 | 外链地址 |
| children | array<[MenuRoute](#menuroute)> | 否 |  |

### UserDto

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| userId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| userName | string | 是 | 登录账号，创建后不可修改；示例 `operator01`；最长 30 |
| nickName | string | 是 | 用户姓名；示例 `运营人员`；最长 30，最短 2 |
| deptId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| phonenumber | string | 否 | 中国大陆手机号码；示例 `13800138000`；最长 11 |
| email | string(email) | 否 | 电子邮箱；示例 `support@example.com`；最长 50 |
| sex | integer | 否 | 0 男，1 女，2 未知；枚举：`0` / `1` / `2`；默认 `2` |
| roleIds | array<string> | 否 |  |
| status | integer | 是 | 0 启用，1 停用；枚举：`0` / `1`；示例 `0` |
| avatar | string | 否 | 头像资源地址；最长 255 |
| remark | string | 否 | 后台备注；最长 200 |
| deptName | string | 否 | 部门名称；示例 `销售部`；最长 30 |
| roleNames | array<string> | 否 |  |
| loginDate | string(date-time) | 否 | ISO 8601 时间，包含时区偏移；示例 `2026-11-30T10:00:00+08:00` |
| createTime | string(date-time) | 否 | ISO 8601 时间，包含时区偏移；示例 `2026-11-30T10:00:00+08:00` |
| updateTime | string(date-time) | 否 | ISO 8601 时间，包含时区偏移；示例 `2026-11-30T10:00:00+08:00` |
| mustChangePassword | boolean | 否 | 下次登录须改密 |

### UserCreate

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| userName | string | 是 | 登录账号，创建后不可修改；示例 `operator01`；最长 30 |
| password | string(password) | 是 | 8–20 位，包含大小写字母、数字、特殊符号四类中的至少三类；最长 20，最短 8 |
| nickName | string | 是 | 用户姓名；示例 `运营人员`；最长 30，最短 2 |
| deptId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| phonenumber | string | 否 | 中国大陆手机号码；示例 `13800138000`；最长 11 |
| email | string(email) | 否 | 电子邮箱；示例 `support@example.com`；最长 50 |
| sex | integer | 否 | 0 男，1 女，2 未知；枚举：`0` / `1` / `2`；默认 `2` |
| roleIds | array<string> | 是 |  |
| status | integer | 否 | 0 启用，1 停用；枚举：`0` / `1`；示例 `0` |
| avatar | string | 否 | 头像资源地址；最长 255 |
| remark | string | 否 | 后台备注；最长 200 |

### UserUpdate

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| userId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| nickName | string | 是 | 用户姓名；示例 `运营人员`；最长 30，最短 2 |
| deptId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| phonenumber | string | 否 | 中国大陆手机号码；示例 `13800138000`；最长 11 |
| email | string(email) | 否 | 电子邮箱；示例 `support@example.com`；最长 50 |
| sex | integer | 否 | 0 男，1 女，2 未知；枚举：`0` / `1` / `2`；默认 `2` |
| roleIds | array<string> | 是 |  |
| status | integer | 否 | 0 启用，1 停用；枚举：`0` / `1`；示例 `0` |
| avatar | string | 否 | 头像资源地址；最长 255 |
| remark | string | 否 | 后台备注；最长 200 |

### RoleDto

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| roleId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| roleName | string | 是 | 角色名称；示例 `内容编辑`；最长 30，最短 2 |
| roleKey | string | 是 | 权限字符；示例 `editor`；最长 50 |
| roleSort | integer | 否 | 数值越小越靠前；示例 `0`；最小 0 |
| dataScope | integer | 是 | 1 全部，2 自定义部门，3 本部门，4 本部门及以下，5 仅本人；枚举：`1` / `2` / `3` / `4` / `5`；示例 `1` |
| menuIds | array<string> | 否 |  |
| deptIds | array<string> | 否 |  |
| status | integer | 是 | 0 启用，1 停用；枚举：`0` / `1`；示例 `0` |
| remark | string | 否 | 后台备注；最长 200 |
| userCount | integer | 否 | 关联用户数；最小 0 |
| createTime | string(date-time) | 否 | ISO 8601 时间，包含时区偏移；示例 `2026-11-30T10:00:00+08:00` |
| updateTime | string(date-time) | 否 | ISO 8601 时间，包含时区偏移；示例 `2026-11-30T10:00:00+08:00` |

### RoleCreate

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| roleName | string | 是 | 角色名称；示例 `内容编辑`；最长 30，最短 2 |
| roleKey | string | 是 | 权限字符；示例 `editor`；最长 50 |
| roleSort | integer | 否 | 数值越小越靠前；示例 `0`；最小 0 |
| dataScope | integer | 是 | 1 全部，2 自定义部门，3 本部门，4 本部门及以下，5 仅本人；枚举：`1` / `2` / `3` / `4` / `5`；示例 `1` |
| menuIds | array<string> | 否 |  |
| deptIds | array<string> | 否 |  |
| status | integer | 否 | 0 启用，1 停用；枚举：`0` / `1`；示例 `0` |
| remark | string | 否 | 后台备注；最长 200 |

### RoleUpdate

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| roleId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| roleName | string | 是 | 角色名称；示例 `内容编辑`；最长 30，最短 2 |
| roleKey | string | 是 | 权限字符；示例 `editor`；最长 50 |
| roleSort | integer | 否 | 数值越小越靠前；示例 `0`；最小 0 |
| dataScope | integer | 否 | 1 全部，2 自定义部门，3 本部门，4 本部门及以下，5 仅本人；枚举：`1` / `2` / `3` / `4` / `5`；示例 `1` |
| menuIds | array<string> | 否 |  |
| deptIds | array<string> | 否 |  |
| status | integer | 否 | 0 启用，1 停用；枚举：`0` / `1`；示例 `0` |
| remark | string | 否 | 后台备注；最长 200 |

### SelectNode

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| label | string | 是 | 节点名称 |
| disabled | boolean | 否 | 是否不可选 |
| children | array<[SelectNode](#selectnode)> | 否 |  |

### MenuDto

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| menuId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| parentId | string | 是 | 父节点 ID。0 表示根。；示例 `0`；最长 19 |
| menuName | string | 是 | 菜单名称；示例 `产品管理`；最长 50，最短 1 |
| menuType | string | 是 | M 目录，C 页面，F 按钮；枚举：`M` / `C` / `F` |
| orderNum | integer | 否 | 数值越小越靠前；示例 `0`；最小 0 |
| path | string | 否 | 管理端路由路径；最长 200 |
| component | string | 否 | 前端组件路径；最长 255 |
| perms | string | 否 | 按钮或接口权限标识；示例 `catalog:product:publish`；最长 100 |
| icon | string | 否 | 图标标识；最长 100 |
| isCache | integer | 否 | 0 缓存，1 不缓存；枚举：`0` / `1` |
| visible | integer | 否 | 0 显示，1 隐藏；枚举：`0` / `1` |
| status | integer | 是 | 0 启用，1 停用；枚举：`0` / `1`；示例 `0` |
| createTime | string(date-time) | 否 | ISO 8601 时间，包含时区偏移；示例 `2026-11-30T10:00:00+08:00` |

### MenuCreate

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| parentId | string | 是 | 父节点 ID。0 表示根。；示例 `0`；最长 19 |
| menuName | string | 是 | 菜单名称；示例 `产品管理`；最长 50，最短 1 |
| menuType | string | 是 | M 目录，C 页面，F 按钮；枚举：`M` / `C` / `F` |
| orderNum | integer | 否 | 数值越小越靠前；示例 `0`；最小 0 |
| path | string | 否 | 管理端路由路径；最长 200 |
| component | string | 否 | 前端组件路径；最长 255 |
| perms | string | 否 | 按钮或接口权限标识；示例 `catalog:product:publish`；最长 100 |
| icon | string | 否 | 图标标识；最长 100 |
| isCache | integer | 否 | 0 缓存，1 不缓存；枚举：`0` / `1` |
| visible | integer | 否 | 0 显示，1 隐藏；枚举：`0` / `1` |
| status | integer | 否 | 0 启用，1 停用；枚举：`0` / `1`；示例 `0` |

### MenuUpdate

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| menuId | string | 是 | 十进制 BIGINT 字符串；示例 `1001`；最长 19 |
| parentId | string | 是 | 父节点 ID。0 表示根。；示例 `0`；最长 19 |
| menuName | string | 是 | 菜单名称；示例 `产品管理`；最长 50，最短 1 |
| menuType | string | 是 | M 目录，C 页面，F 按钮；枚举：`M` / `C` / `F` |
| orderNum | integer | 否 | 数值越小越靠前；示例 `0`；最小 0 |
| path | string | 否 | 管理端路由路径；最长 200 |
| component | string | 否 | 前端组件路径；最长 255 |
| perms | string | 否 | 按钮或接口权限标识；示例 `catalog:product:publish`；最长 100 |
| icon | string | 否 | 图标标识；最长 100 |
| isCache | integer | 否 | 0 缓存，1 不缓存；枚举：`0` / `1` |
| visible | integer | 否 | 0 显示，1 隐藏；枚举：`0` / `1` |
| status | integer | 否 | 0 启用，1 停用；枚举：`0` / `1`；示例 `0` |

### DeptManagementSave

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| parentId | string | 是 | 上级部门 ID，0 表示无上级 |
| deptName | string | 是 | 最长 30，最短 1 |
| orderNum | integer | 是 | 最小 0 |

### DeptManagementNode

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| deptId | string | 是 |  |
| parentId | string | 是 | 上级部门 ID，0 表示无上级 |
| deptName | string | 是 | 最长 30，最短 1 |
| orderNum | integer | 是 | 最小 0 |
| status | integer | 是 | 0 启用，1 停用；枚举：`0` / `1` |
| children | array<[DeptManagementNode](#deptmanagementnode)> | 是 |  |

## 错误响应

错误响应统一为 `ApiError` 结构：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| code | integer | 是 | 与 HTTP 状态码一致 |
| msg | string | 是 | 可展示给用户的错误信息 |
| data | object | 是 |  |
| data.reason | string | 是 | 业务错误标识 |
| data.fields | map<string, string> | 否 | 字段级校验提示，键为请求字段名。 |
| data.currentVersion | integer(int64) | 否 | 读取记录时获得的版本号，用于并发更新校验；示例 `1`；最小 1 |
| data.childCount | integer | 否 | 关联子节点数量 |
| data.productCount | integer | 否 | 关联产品数量 |

| HTTP 状态 | 含义 |
| --- | --- |
| 400 | 请求参数错误 |
| 401 | 登录状态已失效 |
| 403 | 权限或数据范围不足 |
| 404 | 资源不存在 |
| 409 | 业务冲突 |
| 413 | 文件大小超过限制 |
| 415 | 不支持的文件类型 |
| 429 | 提交过于频繁 |
| 500 | 系统繁忙 |
| 503 | 服务暂不可用，请稍后重试 |

示例：

```json
{"code": 400, "msg": "请求参数错误", "data": {"reason": "BAD_REQUEST"}}
```

## 框架保留接口（不在 OpenAPI 契约内）

以下两个日志查询接口沿用若依框架原有路由与响应结构（分页数据在 `rows` 而非 `data`），由管理端日志页面调用，网关已转发 `/monitor` 前缀。它们不属于 OpenAPI 契约范围，契约测试仅覆盖 `/api/*` 路径。

### 操作日志分页查询

`GET /monitor/operlog/list`

认证：Bearer Token；权限码：`monitor:operlog:list`。

**请求参数**

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| pageNum | integer | 否 | 从 1 开始，默认 1 |
| pageSize | integer | 否 | 每页条数，默认 10 |
| title | string | 否 | 系统模块，包含匹配 |
| operName | string | 否 | 操作人员，包含匹配 |
| operIp | string | 否 | 操作 IP，包含匹配 |
| businessType | integer | 否 | 业务类型精确匹配 |
| status | integer | 否 | 0 成功，1 失败 |
| params[beginTime] | string | 否 | 操作时间起（含） |
| params[endTime] | string | 否 | 操作时间止（含） |

**成功响应**：`{code, msg, total, rows}`，`rows` 按时间倒序，主要字段：

| 字段 | 说明 |
| --- | --- |
| operId | 日志编号 |
| title | 系统模块 |
| businessType | 业务类型 |
| requestMethod | 请求方法 |
| operName | 操作人员 |
| operIp | 操作 IP |
| status | 0 成功，1 失败 |
| operTime | 操作时间 |
| costTime | 耗时（毫秒） |

### 登录日志分页查询

`GET /monitor/logininfor/list`

认证：Bearer Token；权限码：`monitor:logininfor:list`。

**请求参数**

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| pageNum | integer | 否 | 从 1 开始，默认 1 |
| pageSize | integer | 否 | 每页条数，默认 10 |
| userName | string | 否 | 账号，包含匹配 |
| ipaddr | string | 否 | 登录 IP，包含匹配 |
| status | string | 否 | 0 成功，1 失败 |
| params[beginTime] | string | 否 | 登录时间起（含） |
| params[endTime] | string | 否 | 登录时间止（含） |

**成功响应**：`{code, msg, total, rows}`，`rows` 按时间倒序，主要字段：

| 字段 | 说明 |
| --- | --- |
| infoId | 日志编号 |
| userName | 账号 |
| ipaddr | 登录 IP |
| loginLocation | 登录地点 |
| browser | 浏览器 |
| os | 操作系统 |
| status | 0 成功，1 失败 |
| msg | 提示 |
| loginTime | 登录时间 |

