FROM nginx:1.25-alpine

RUN rm -f /etc/nginx/conf.d/default.conf
COPY demo.conf /etc/nginx/conf.d/demo.conf
COPY index.html /usr/share/nginx/html/index.html
COPY health /usr/share/nginx/html/health

EXPOSE 8080
CMD ["nginx", "-g", "daemon off;"]
