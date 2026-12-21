import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { from, switchMap } from 'rxjs';
import { config } from '../config';
import { AuthService } from './auth.service';

/** Ajoute le jeton aux appels vers nos API, et seulement à ceux-là. */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  if (!req.url.startsWith(config.gatewayUrl + '/')) {
    return next(req);
  }
  return from(inject(AuthService).token()).pipe(
    switchMap((token) => next(req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }))),
  );
};
