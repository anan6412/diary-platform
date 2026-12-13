# 前端镜像：Vite 构建产物 + nginx 静态服务
#
# 两阶段的原因和 backend 一样：构建需要 node 与全部 devDependencies（约 200MB），
# 运行只需要一份静态文件 + 一个 nginx。单阶段镜像会把 node_modules 也打进去，
# 体积从几十 MB 涨到几百 MB，而这些依赖在运行时一行都用不上。
FROM node:20-alpine AS builder

WORKDIR /build

# 先只拷依赖清单：只要依赖没变，这一层的缓存就一直有效，
# 改一行源码不会触发重新 npm ci（那是整个构建里最慢的一步）
COPY package.json package-lock.json ./
RUN npm ci

COPY . .
RUN npm run build

FROM nginx:1.27-alpine

# 覆盖默认站点配置：SPA 的 history 路由要回落到 index.html，
# 并把 /api 与 /ws 反代到后端容器（否则浏览器会打到 nginx 自己身上）
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=builder /build/dist /usr/share/nginx/html

EXPOSE 80
