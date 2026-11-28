import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ValidationService } from '@core/services/validation.service';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { App } from './app';

describe('App', () => {
  it('should load validation rules on startup', async () => {
    const loadRules = vi.fn(() =>
      of({
        maxTitleLength: 100,
        maxFileSize: 1024,
        allowedContentTypes: ['application/pdf'],
      }),
    );

    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([]), { provide: ValidationService, useValue: { loadRules } }],
    }).compileComponents();

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();

    expect(loadRules).toHaveBeenCalledOnce();
  });
});
