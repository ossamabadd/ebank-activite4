import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { EMPTY, Observable, expand, reduce } from 'rxjs';
import { Product, ProductDraft } from '../models';
import { environment } from '../../environments/environment';

@Injectable({ providedIn: 'root' })
export class ProductService {
  private readonly http = inject(HttpClient);
  private readonly host = environment.productsApiUrl;

  getAllProducts(): Observable<Product[]> {
    // The API is paginated. Load every page before applying the live client filter.
    const pageSize = 100;
    const page = (index: number) => this.http.get<Product[]>(this.host, {
      params: { page: index, size: pageSize },
    });
    return page(0).pipe(
      expand((batch, index) => batch.length === pageSize ? page(index + 1) : EMPTY),
      reduce((products, batch) => [...products, ...batch], [] as Product[]),
    );
  }

  saveProduct(value: ProductDraft, id?: number): Observable<Product> {
    return id === undefined
      ? this.http.post<Product>(this.host, value)
      : this.http.put<Product>(`${this.host}/${id}`, value);
  }

  deleteProduct(product: Pick<Product, 'id'>): Observable<void> {
    return this.http.delete<void>(`${this.host}/${product.id}`);
  }

  setSelected(product: Pick<Product, 'id'>, selected: boolean): Observable<Product> {
    return this.http.patch<Product>(`${this.host}/${product.id}/selection`, { selected });
  }
}
